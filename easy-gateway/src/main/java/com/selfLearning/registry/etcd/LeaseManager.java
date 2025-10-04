package com.selfLearning.registry.etcd;

import io.etcd.jetcd.Lease;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.*;

/**
 * LeaseManager类负责管理租约(Lease)的生命周期，包括租约的授予、保持活跃和取消等功能。
 * 使用定时任务定期续租，并在续租失败时尝试重新授予租约。
 */
@Slf4j
public class LeaseManager {

    // 租约客户端，用于与租约服务交互
    private final Lease leaseClient;
    // 定时线程池，用于执行保持活跃的任务
    private final ScheduledExecutorService scheduler;
    // 存储实例键与对应的保持活跃任务的映射
    private final ConcurrentMap<String, ScheduledFuture<?>> keepaliveTasks = new ConcurrentHashMap<>();
    // 存储实例键与对应的租约ID的映射
    private final ConcurrentMap<String, Long> instanceLeaseIdMap = new ConcurrentHashMap<>();

    /**
     * 回调接口，用于在租约续租失败时重新授予租约
     */
    public interface RegrantCallback {
        void regrantAndPut(String instanceKey) throws Exception;
    }

    // 重新授予租约的回调实现
    private final RegrantCallback regrantCallback;

    /**
     * 构造函数
     * @param leaseClient 租约客户端
     * @param poolSize 定时线程池大小
     * @param regrantCallback 重新授予租约的回调实现
     */
    public LeaseManager(Lease leaseClient, int poolSize, RegrantCallback regrantCallback) {
        this.leaseClient = leaseClient;
        this.scheduler = Executors.newScheduledThreadPool(poolSize);
        this.regrantCallback = regrantCallback;
    }

    /**
     * 授予一个新的租约
     * @param ttlSeconds 租约的生存时间（秒）
     * @return 租约ID
     * @throws Exception 可能抛出的异常
     */
    public long grantLease(long ttlSeconds) throws Exception {
        return leaseClient.grant(ttlSeconds).get().getID();
    }

    /**
     * 开始为指定实例保持租约活跃状态
     * @param instanceKey 实例的唯一标识
     * @param leaseId 租约ID
     * @param ttlSeconds 租约的生存时间（秒）
     */
    public void startKeepAlive(final String instanceKey, final long leaseId, final long ttlSeconds) {
        // 计算保持活跃任务的执行间隔，至少为1秒
        long interval = Math.max(1, ttlSeconds / 3);
        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(() -> {
            try {
                // 尝试保持租约活跃
                leaseClient.keepAliveOnce(leaseId).get();
            } catch (Exception ex) {
                // 如果保持活跃失败，记录警告并尝试重新授予租约
                log.warn("keepAliveOnce failed for {} leaseId={}, will call regrant callback", instanceKey, leaseId, ex);
                try {
                    regrantCallback.regrantAndPut(instanceKey);
                } catch (Exception rex) {
                    log.error("regrant callback failed for {}", instanceKey, rex);
                }
            }
        }, interval, interval, TimeUnit.SECONDS);

        // 将新的保持活跃任务存入映射，并取消之前的任务（如果存在）
        ScheduledFuture<?> prev = keepaliveTasks.put(instanceKey, future);
        if (prev != null) prev.cancel(true);
        // 更新实例与租约ID的映射
        instanceLeaseIdMap.put(instanceKey, leaseId);
    }

    /**
     * 取消指定实例的租约保持
     * @param instanceKey 实例的唯一标识
     */
    public void cancelKeepAlive(String instanceKey) {
        // 从映射中移除并取消保持活跃任务
        ScheduledFuture<?> f = keepaliveTasks.remove(instanceKey);
        if (f != null) f.cancel(true);
        // 获取并移除租约ID
        Long leaseId = instanceLeaseIdMap.remove(instanceKey);
        if (leaseId != null) {
            try { leaseClient.revoke(leaseId).get(); } catch (Exception e) {
                log.warn("revoke lease {} for {} failed", leaseId, instanceKey, e);
            }
        }
    }

    public void shutdown() {
        keepaliveTasks.values().forEach(f -> f.cancel(true));
        keepaliveTasks.clear();
        instanceLeaseIdMap.clear();
        scheduler.shutdownNow();
    }
}