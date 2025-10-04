package com.selfLearning.registry.etcd;

import cn.hutool.json.JSONUtil;
import com.selfLearning.domain.Instance;
import io.etcd.jetcd.ByteSequence;
import io.etcd.jetcd.KV;
import io.etcd.jetcd.kv.GetResponse;
import io.etcd.jetcd.options.GetOption;
import io.etcd.jetcd.options.PutOption;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
/**
 * 服务注册表实现类，用于管理服务的注册、发现和注销
 * 使用etcd作为后端存储，实现了服务实例的动态注册和发现功能
 */
@Slf4j
public class ServiceRegistryImpl {

    // KV客户端，用于与etcd交互
    private final KV kv;
    // 租约管理器，用于管理服务实例的租约
    private final LeaseManager leaseManager;
    // 服务前缀，用于构建服务实例的key
    private final String servicesPrefix;
    // 实例值缓存，用于存储已注册的服务实例信息
    private final ConcurrentHashMap<String, String> instanceValueCache = new ConcurrentHashMap<>();
    // 默认的TTL（生存时间），单位为秒
    private final long defaultTtlSeconds;

    /**
     * 构造函数，初始化服务注册表
     * @param rootPrefix 根前缀
     * @param defaultTtlSeconds 默认TTL时间
     */
    public ServiceRegistryImpl(KV kv, LeaseManager leaseManager, String rootPrefix, long defaultTtlSeconds) {
        this.kv = kv;
        this.leaseManager = leaseManager;
        this.servicesPrefix = rootPrefix.endsWith("/") ? rootPrefix + "services/" : rootPrefix + "/services/";
        this.defaultTtlSeconds = defaultTtlSeconds;
    }

    /**
     * 将字符串转换为ByteSequence
     * @param s 要转换的字符串
     * @return ByteSequence对象
     */
    private static ByteSequence bytes(String s) {
        return ByteSequence.from(s, StandardCharsets.UTF_8);
    }

    /**
     * 构建服务实例的key
     * @param serviceId 服务ID
     * @param instanceId 实例ID
     * @return 完整的实例key
     */
    private String buildInstanceKey(String serviceId, String instanceId) {
        return servicesPrefix + serviceId + "/instances/" + instanceId;
    }

    /**
     * 注册服务实例
     * @param serviceId 服务ID
     * @param inst 服务实例信息
     * @param ttlSeconds 租约时间（秒）
     * @throws Exception 注册过程中可能出现的异常
     */
    public void registerInstance(String serviceId, Instance inst, long ttlSeconds) throws Exception {
        String instanceKey = buildInstanceKey(serviceId, inst.getId());
        String value = JSONUtil.toJsonStr(inst);
        long ttl = ttlSeconds > 0 ? ttlSeconds : defaultTtlSeconds;

        // 创建租约
        long leaseId = leaseManager.grantLease(ttl);
        PutOption putOption = PutOption.newBuilder().withLeaseId(leaseId).build();
        // 将服务实例信息存储到etcd
        kv.put(bytes(instanceKey), bytes(value), putOption).get();

        // 更新本地缓存
        instanceValueCache.put(instanceKey, value);
        // 启动续约任务
        leaseManager.startKeepAlive(instanceKey, leaseId, ttl);
        log.info("registerInstance {} (leaseId={})", instanceKey, leaseId);
    }

    /**
     * 重新授予租约并更新服务实例信息
     * @param instanceKey 实例key
     * @throws Exception 更新过程中可能出现的异常
     */
    public void regrantAndPut(String instanceKey) throws Exception {
        String value = instanceValueCache.get(instanceKey);
        if (value == null) {
            log.warn("no cached value to re-put for {}", instanceKey);
            return;
        }
        // 创建新的租约
        long leaseId = leaseManager.grantLease(defaultTtlSeconds);
        PutOption putOption = PutOption.newBuilder().withLeaseId(leaseId).build();
        // 更新服务实例信息
        kv.put(bytes(instanceKey), bytes(value), putOption).get();
        // 启动新的续约任务
        leaseManager.startKeepAlive(instanceKey, leaseId, defaultTtlSeconds);
        log.info("regranted and re-put instanceKey={} leaseId={}", instanceKey, leaseId);
    }

    /**
     * 注销服务实例
     * @param serviceId 服务ID
     * @param instanceId 实例ID
     */
    public void unregisterInstance(String serviceId, String instanceId) {
        String instanceKey = buildInstanceKey(serviceId, instanceId);
        try { kv.delete(bytes(instanceKey)).get(); } catch (Exception e) { log.warn("unregisterInstance delete fail {}", instanceKey, e); }
        instanceValueCache.remove(instanceKey);
        leaseManager.cancelKeepAlive(instanceKey);
        log.info("unregisterInstance {}", instanceKey);
    }

    public List<Instance> discoverInstances(String serviceId) {
        String prefix = servicesPrefix + serviceId + "/instances/";
        try {
            GetOption option = GetOption.newBuilder().withPrefix(bytes(prefix)).build();
            GetResponse resp = kv.get(bytes(prefix), option).get();
            return resp.getKvs().stream()
                    .map(kv -> JSONUtil.toBean(kv.getValue().toString(StandardCharsets.UTF_8), Instance.class))
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("discoverInstances fail for serviceId={}", serviceId, e);
            return Collections.emptyList();
        }
    }

    public void shutdown() {
        instanceValueCache.clear();
    }
}