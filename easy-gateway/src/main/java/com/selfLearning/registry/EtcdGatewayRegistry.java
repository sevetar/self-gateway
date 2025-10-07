package com.selfLearning.registry;

import cn.hutool.json.JSONUtil;
import com.selfLearning.config.RegistryConfig;
import com.selfLearning.domain.Instance;
import com.selfLearning.domain.Route;
import com.selfLearning.event.RouteChangeListener;
import com.selfLearning.event.ServiceChangeListener;
import io.etcd.jetcd.*;
import io.etcd.jetcd.kv.GetResponse;
import io.etcd.jetcd.options.GetOption;
import io.etcd.jetcd.options.PutOption;
import io.etcd.jetcd.options.WatchOption;
import io.etcd.jetcd.watch.WatchEvent;
import io.etcd.jetcd.watch.WatchResponse;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Slf4j
public class EtcdGatewayRegistry implements Registry{

    private Client client;
    private KV kvClient;
    private Lease leaseClient;
    private Watch watchClient;

    private static final String ETCD_ROOT = "/gateway/";
    private static final String ROUTES_PREFIX = ETCD_ROOT + "routes/";
    private static final String SERVICES_PREFIX = ETCD_ROOT + "services/";


  // 用于存储租约保持活动的任务映射，键为实例ID，值为ScheduledFuture对象
  private final ConcurrentHashMap<String, ScheduledFuture<?>> leaseKeepAliveTasks = new ConcurrentHashMap<>();
  // 用于存储实例租约到期时间映射，键为实例ID，值为租约到期时间戳
  private final ConcurrentHashMap<String, Long> instanceLeaseMap = new ConcurrentHashMap<>();

  // 用于执行租约保持活动的调度线程池，大小为2
  private final ScheduledExecutorService keepAliveScheduler = Executors.newScheduledThreadPool(2);

  // 用于存储观察者列表，使用CopyOnWriteArrayList保证线程安全
  private final List<Watch.Watcher> watchers = new CopyOnWriteArrayList<>();

  // 路程变化监听器列表，使用CopyOnWriteArrayList保证线程安全
  private final List<RouteChangeListener> routeListeners = new CopyOnWriteArrayList<>();
  // 服务变化监听器列表，使用CopyOnWriteArrayList保证线程安全
  private final List<ServiceChangeListener> serviceListeners = new CopyOnWriteArrayList<>();


    /**
     * 初始化 etcd 客户端并启动 watch（非阻塞，listener 回调异步执行）
     */
    public void init(RegistryConfig registryConfig) {
        client = Client.builder()
                .endpoints(registryConfig.getAddress())
                .connectTimeout(Duration.ofMillis(registryConfig.getTimeout()))
                .build();
        kvClient = client.getKVClient();
        leaseClient = client.getLeaseClient();
        watchClient = client.getWatchClient();
        log.info("etcd gateway registry init success, endpoints={}", registryConfig.getAddress());
        startWatch();
    }

    // -------------------- Route APIs --------------------

    public void putRoute(Route route) throws Exception {
        String key = ROUTES_PREFIX + route.getId();
        String value = JSONUtil.toJsonStr(route);
        // 注意：这里用了同步 .get()，用于 demo/面试快速实现。生产建议使用异步或在独立线程里执行阻塞调用。
        kvClient.put(bytes(key), bytes(value)).get();
        log.info("putRoute {} -> {}", key, value);
    }

    public void deleteRoute(String routeId) throws Exception {
        String key = ROUTES_PREFIX + routeId;
        kvClient.delete(bytes(key)).get();
        log.info("deleteRoute {}", key);
    }

    public List<Route> getAllRoutes() {
        try {
            GetOption option = GetOption.newBuilder().withPrefix(bytes(ROUTES_PREFIX)).build();
            GetResponse resp = kvClient.get(bytes(ROUTES_PREFIX), option).get();
            return resp.getKvs().stream()
                    .map(kv -> JSONUtil.toBean(kv.getValue().toString(StandardCharsets.UTF_8), Route.class))
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("getAllRoutes fail", e);
            return Collections.emptyList();
        }
    }

    // -------------------- Service / Instance APIs --------------------

    /**
     * 注册实例：会创建 lease 并定时续约（心跳）
     *
     * @param serviceId  逻辑服务名
     * @param instance   Instance 对象（id 唯一）
     * @param ttlSeconds lease TTL
     */
    public void registerInstance(String serviceId, Instance instance, long ttlSeconds) throws Exception {
        String instanceKey = buildInstanceKey(serviceId, instance.getId());
        String value = JSONUtil.toJsonStr(instance);

        // grant lease
        long leaseId = leaseClient.grant(ttlSeconds).get().getID();
        instanceLeaseMap.put(instanceKey, leaseId);

        PutOption putOption = PutOption.newBuilder().withLeaseId(leaseId).build();
        kvClient.put(bytes(instanceKey), bytes(value), putOption).get();

        // schedule keepalive periodically (ttlSeconds/3)
        long keepInterval = Math.max(1, ttlSeconds / 3);
        ScheduledFuture<?> future = keepAliveScheduler.scheduleAtFixedRate(() -> {
            try {
                leaseClient.keepAliveOnce(leaseId).get();
                //log.debug("kept alive leaseId={} for {}", leaseId, instanceKey);
            } catch (Exception ex) {
                log.warn("lease keepAlive failed for {} leaseId={}, ex={}", instanceKey, leaseId, ex.toString());
            }
        }, keepInterval, keepInterval, TimeUnit.SECONDS);

        // cancel previous if exists
        ScheduledFuture<?> prev = leaseKeepAliveTasks.put(instanceKey, future);
        if (prev != null) prev.cancel(true);

        log.info("registerInstance {} -> {} (leaseId={})", serviceId, instanceKey, leaseId);
    }

    public void unregisterInstance(String serviceId, String instanceId) {
        String instanceKey = buildInstanceKey(serviceId, instanceId);
        try {
            kvClient.delete(bytes(instanceKey)).get();
        } catch (Exception e) {
            log.warn("unregisterInstance delete fail {}", instanceKey, e);
        }

        // cancel keepalive and revoke lease if present
        ScheduledFuture<?> f = leaseKeepAliveTasks.remove(instanceKey);
        if (f != null) f.cancel(true);
        Long leaseId = instanceLeaseMap.remove(instanceKey);
        if (leaseId != null) {
            try {
                leaseClient.revoke(leaseId).get();
            } catch (Exception e) {
                log.warn("revoke lease {} for {} failed", leaseId, instanceKey, e);
            }
        }
        log.info("unregisterInstance {}", instanceKey);
    }

    public List<Instance> discoverInstances(String serviceId) {
        String prefix = SERVICES_PREFIX + serviceId + "/instances/";
        try {
            GetOption option = GetOption.newBuilder().withPrefix(bytes(prefix)).build();
            GetResponse resp = kvClient.get(bytes(prefix), option).get();
            return resp.getKvs().stream()
                    .map(kv -> JSONUtil.toBean(kv.getValue().toString(StandardCharsets.UTF_8), Instance.class))
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("discoverInstances fail for serviceId={}", serviceId, e);
            return Collections.emptyList();
        }
    }

    // -------------------- Watch / Listener --------------------

    public void addRouteChangeListener(RouteChangeListener l) {
        routeListeners.add(l);
    }

    public void addServiceChangeListener(ServiceChangeListener l) {
        serviceListeners.add(l);
    }

    /**
     * 启动两个 prefix 的 watcher：routes 和 services
     * 使用 jetcd 的 Watch.Listener 回调模式（适用于 jetcd 0.7.x）
     */
    private void startWatch() {
        // watch routes prefix
        try {
            ByteSequence routePrefix = bytes(ROUTES_PREFIX);
            WatchOption routeOpt = WatchOption.newBuilder().withPrefix(routePrefix).build();

            Watch.Watcher routeWatcher = watchClient.watch(routePrefix, routeOpt, new Watch.Listener() {
                @Override
                public void onNext(WatchResponse watchResponse) {
                    for (WatchEvent event : watchResponse.getEvents()) {
                        try {
                            handleRouteWatchEvent(event);
                        } catch (Exception ex) {
                            log.warn("handleRouteWatchEvent error", ex);
                        }
                    }
                }

                @Override
                public void onError(Throwable throwable) {
                    log.error("route watch error", throwable);
                }

                @Override
                public void onCompleted() {
                    log.info("route watch completed");
                }
            });
            watchers.add(routeWatcher);
        } catch (Exception e) {
            log.error("start route watcher failed", e);
        }

        // watch services prefix
        try {
            ByteSequence svcPrefix = bytes(SERVICES_PREFIX);
            WatchOption svcOpt = WatchOption.newBuilder().withPrefix(svcPrefix).build();

            Watch.Watcher svcWatcher = watchClient.watch(svcPrefix, svcOpt, new Watch.Listener() {
                @Override
                public void onNext(WatchResponse watchResponse) {
                    for (WatchEvent event : watchResponse.getEvents()) {
                        try {
                            handleServiceWatchEvent(event);
                        } catch (Exception ex) {
                            log.warn("handleServiceWatchEvent error", ex);
                        }
                    }
                }

                @Override
                public void onError(Throwable throwable) {
                    log.error("service watch error", throwable);
                }

                @Override
                public void onCompleted() {
                    log.info("service watch completed");
                }
            });
            watchers.add(svcWatcher);
        } catch (Exception e) {
            log.error("start service watcher failed", e);
        }
    }

    private void handleRouteWatchEvent(WatchEvent event) {
        WatchEvent.EventType type = event.getEventType();
        String key = extractKeyFromWatchEvent(event);
        if (key == null) {
            log.warn("route event without key, skip");
            return;
        }
        if (type == WatchEvent.EventType.PUT) {
            String routeId = extractIdFromRouteKey(key);
            String val = extractValueFromWatchEvent(event);
            if (val == null) {
                log.warn("route PUT but value null for key={}", key);
                return;
            }
            Route route = JSONUtil.toBean(val, Route.class);
            log.info("route PUT {} -> {}", routeId, val);
            for (RouteChangeListener l : routeListeners) {
                try {
                    l.onRouteAddedOrUpdated(route);
                } catch (Exception ex) {
                    log.warn("route listener error", ex);
                }
            }
        } else if (type == WatchEvent.EventType.DELETE) {
            String routeId = extractIdFromRouteKey(key);
            log.info("route DELETE {}", routeId);
            for (RouteChangeListener l : routeListeners) {
                try {
                    l.onRouteDeleted(routeId);
                } catch (Exception ex) {
                    log.warn("route listener error", ex);
                }
            }
        }
    }

    private void handleServiceWatchEvent(WatchEvent event) {
        WatchEvent.EventType type = event.getEventType();
        String key = extractKeyFromWatchEvent(event);
        if (key == null) {
            log.warn("service event without key, skip");
            return;
        }
        // key pattern: /gateway/services/{serviceId}/instances/{instanceId}
        ParsedInstanceKey pik = parseInstanceKey(key);
        if (pik == null) return;

        if (type == WatchEvent.EventType.PUT) {
            String val = extractValueFromWatchEvent(event);
            if (val == null) {
                log.warn("service PUT but value null for key={}", key);
                return;
            }
            Instance inst = JSONUtil.toBean(val, Instance.class);
            log.info("service instance PUT {}/{} -> {}", pik.serviceId, pik.instanceId, val);
            for (ServiceChangeListener l : serviceListeners) {
                try {
                    l.onInstanceAdded(pik.serviceId, inst);
                } catch (Exception ex) {
                    log.warn("service listener error", ex);
                }
            }
        } else if (type == WatchEvent.EventType.DELETE) {
            log.info("service instance DELETE {}/{}", pik.serviceId, pik.instanceId);
            for (ServiceChangeListener l : serviceListeners) {
                try {
                    l.onInstanceRemoved(pik.serviceId, pik.instanceId);
                } catch (Exception ex) {
                    log.warn("service listener error", ex);
                }
            }
        }
    }

    // -------------------- Helpers --------------------

    private String buildInstanceKey(String serviceId, String instanceId) {
        // safe key: /gateway/services/{serviceId}/instances/{instanceId}
        return SERVICES_PREFIX + serviceId + "/instances/" + instanceId;
    }

    private String extractIdFromRouteKey(String key) {
        if (!key.startsWith(ROUTES_PREFIX)) return key;
        return key.substring(ROUTES_PREFIX.length());
    }

    private ParsedInstanceKey parseInstanceKey(String key) {
        if (!key.startsWith(SERVICES_PREFIX)) return null;
        String suffix = key.substring(SERVICES_PREFIX.length()); // {serviceId}/instances/{instanceId}
        String[] parts = suffix.split("/", 3);
        if (parts.length < 3) return null;
        // expect parts = [serviceId, "instances", instanceId]
        if (!"instances".equals(parts[1])) return null;
        String serviceId = parts[0];
        String instanceId = parts[2];
        return new ParsedInstanceKey(serviceId, instanceId);
    }

    /**
     * 从 WatchEvent 中稳健地获取 key（兼容 PUT 和 DELETE）
     */
    private String extractKeyFromWatchEvent(WatchEvent event) {
        try {
            if (event.getKeyValue() != null && event.getKeyValue().getKey() != null) {
                return event.getKeyValue().getKey().toString(StandardCharsets.UTF_8);
            } else {
                return null;
            }
        } catch (Exception ex) {
            log.warn("extractKeyFromWatchEvent error", ex);
            return null;
        }
    }


    /**
     * 从 WatchEvent 中稳健地获取 value（通常用于 PUT）
     */
    private String extractValueFromWatchEvent(WatchEvent event) {
        try {
            if (event.getKeyValue() != null && event.getKeyValue().getValue() != null) {
                ByteSequence val = event.getKeyValue().getValue();
                if (!val.isEmpty()) {
                    return val.toString(StandardCharsets.UTF_8);
                }
            }
            // DELETE 事件时 value 为空，直接返回 null
            return null;
        } catch (Exception ex) {
            log.warn("extractValueFromWatchEvent error", ex);
            return null;
        }
    }


    private static class ParsedInstanceKey {
        String serviceId;
        String instanceId;

        ParsedInstanceKey(String s, String i) {
            this.serviceId = s;
            this.instanceId = i;
        }
    }

    private ByteSequence bytes(String s) {
        return ByteSequence.from(s, StandardCharsets.UTF_8);
    }

    /**
     * 关闭资源并取消所有 keepalive / watchers
     */
    public void destroy() {
        log.info("destroy etcd gateway registry");
        // cancel keepalives
        leaseKeepAliveTasks.values().forEach(f -> {
            if (f != null) f.cancel(true);
        });
        leaseKeepAliveTasks.clear();
        instanceLeaseMap.clear();

        // close watchers
        for (Watch.Watcher w : watchers) {
            try {
                if (w != null) w.close();
            } catch (Exception e) {
                log.warn("close watcher error", e);
            }
        }
        watchers.clear();

        keepAliveScheduler.shutdownNow();
        try {
            if (kvClient != null) kvClient.close();
            if (leaseClient != null) leaseClient.close();
            if (watchClient != null) watchClient.close();
            if (client != null) client.close();
        } catch (Exception e) {
            log.warn("close etcd client error", e);
        }
    }
}
