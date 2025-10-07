package com.selfLearning.registry;

import com.selfLearning.domain.Instance;
import com.selfLearning.domain.Route;
import com.selfLearning.event.ServiceChangeListener;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
public class InstanceRegistry implements ServiceChangeListener {

    /**
     * key = serviceId
     * value = immutable snapshot list of Instance
     */
    private final ConcurrentHashMap<String, List<Instance>> instances = new ConcurrentHashMap<>();

    /**
     * 通过 Route 列表生成默认实例映射并注册
     * 默认的 instance 的 host + port 取自 route.directUris
     */
    public void initFromRoutes(List<Route> routes) {
        if (routes == null || routes.isEmpty()) return;
        Map<String, List<Instance>> serviceToInstances = new HashMap<>();
        for (Route r : routes) {
            String serviceId = r.getServiceId();
            if (serviceId == null || serviceId.isEmpty()) {
                serviceId = r.getId();
            }
            if (serviceId == null) continue;

            if (r.getDirectUris() != null) {
                for (String uri : r.getDirectUris()) {
                    try {
                        java.net.URI u = new java.net.URI(uri);
                        String host = u.getHost();
                        int port = u.getPort();

                        if (host == null || port == -1) {
                            log.warn("Invalid directUri: {}", uri);
                            continue;
                        }
                        Instance instance = new Instance();
                        instance.setId("inst-" + host + ":" + port);
                        instance.setHost(host);
                        instance.setPort(port);
                        instance.setWeight(100);
                        instance.setMeta(Map.of("source", "static-file"));
                        serviceToInstances.computeIfAbsent(serviceId, k -> new ArrayList<>()).add(instance);
                    } catch (Exception e) {
                        log.warn("Failed to parse directUri: {}", uri, e);
                    }
                }
            }
        }

        // 将解析好的实例写入到 this.instances（注意要写入不可变快照）
        for (Map.Entry<String, List<Instance>> e : serviceToInstances.entrySet()) {
            List<Instance> safe = Collections.unmodifiableList(new ArrayList<>(e.getValue()));
            instances.put(e.getKey(), safe);
        }

        log.info("this is serviceToInstances's map{}", serviceToInstances);
        log.info("Initialized instances from static routes: {}", serviceToInstances.size());
    }


    /**
     * 从注册中心初始化某个 service 的实例列表（启动时同步用）
     */
    public void initFromRegistry(String serviceId, List<Instance> list) {
        if (serviceId == null) return;
        List<Instance> safe = list == null || list.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(list));
        instances.put(serviceId, safe);
        log.info("InstanceRegistry initialized serviceId={} with {} instances", serviceId, safe.size());
    }

    /**
     * 新增或更新一个实例（由 watch 回调或 API 调用）
     */
    public void putInstance(String serviceId, Instance inst) {
        if (serviceId == null || inst == null || inst.getId() == null) return;
        instances.compute(serviceId, (k, old) -> {
            List<Instance> base = (old == null) ? new ArrayList<>() : new ArrayList<>(old);
            // replace if id exists
            boolean replaced = false;
            for (int i = 0; i < base.size(); i++) {
                if (Objects.equals(base.get(i).getId(), inst.getId())) {
                    base.set(i, inst);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) base.add(inst);
            return Collections.unmodifiableList(base);
        });
        log.info("Instance added/updated: serviceId={}, instance={}", serviceId, inst);
    }

    /**
     * 删除实例
     */
    public void deleteInstance(String serviceId, String instanceId) {
        if (serviceId == null || instanceId == null) return;
        instances.computeIfPresent(serviceId, (k, old) -> {
            List<Instance> base = new ArrayList<>(old);
            base.removeIf(i -> instanceId.equals(i.getId()));
            return base.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(base);
        });
        log.info("Instance removed: serviceId={}, instanceId={}", serviceId, instanceId);
    }

    /**
     * 获取某个服务的实例快照（不可修改）
     */
    public List<Instance> getInstances(String serviceId) {
        if (serviceId == null) return Collections.emptyList();
        List<Instance> list = instances.get(serviceId);
        return list == null ? Collections.emptyList() : list;
    }


    /**
     * 获取所有服务实例映射（用于管理界面、调试）
     */
    public Map<String, List<Instance>> getAllInstances() {
        return new HashMap<>(instances);
    }

    /**
     * 清空
     */
    public void clear() {
        instances.clear();
        log.info("InstanceRegistry cleared");
    }

    /* ----------------- ServiceChangeListener 回调实现 ----------------- */

    @Override
    public void onInstanceAdded(String serviceId, Instance instance) {
        putInstance(serviceId, instance);
    }

    @Override
    public void onInstanceUpdated(String serviceId, Instance instance) {
        putInstance(serviceId, instance);
    }

    @Override
    public void onInstanceRemoved(String serviceId, String instanceId) {
        deleteInstance(serviceId, instanceId);
    }
}
