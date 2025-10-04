package com.selfLearning.registry.etcd;

import cn.hutool.json.JSONUtil;
import com.selfLearning.event.RouteChangeListener;
import com.selfLearning.event.ServiceChangeListener;
import io.etcd.jetcd.Watch;
import io.etcd.jetcd.options.WatchOption;
import io.etcd.jetcd.watch.WatchEvent;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * WatchManager类负责管理对etcd中路由和服务变更的监听
 * 它使用Watch客户端来监听指定前缀下的变更事件，并通过监听器通知相应的变更
 */
@Slf4j
public class WatchManager {

    // Watch客户端，用于与etcd交互
    private final Watch watchClient;
    // 路由前缀路径
    private final String routesPrefix;
    // 服务前缀路径
    private final String servicesPrefix;

    // 存储所有watcher的列表，使用CopyOnWriteArrayList保证线程安全
    private final List<Watch.Watcher> watchers = new CopyOnWriteArrayList<>();
    // 存储路由变更监听器的列表，使用CopyOnWriteArrayList保证线程安全
    private final List<RouteChangeListener> routeListeners = new CopyOnWriteArrayList<>();
    // 存储服务变更监听器的列表，使用CopyOnWriteArrayList保证线程安全
    private final List<ServiceChangeListener> serviceListeners = new CopyOnWriteArrayList<>();

    /**
     * 构造函数
     * @param watchClient etcd的Watch客户端
     * @param rootPrefix 根前缀路径，会自动添加routes和services子路径
     */
    public WatchManager(Watch watchClient, String rootPrefix) {
        this.watchClient = watchClient;
        // 确保前缀路径格式正确，以'/'结尾
        this.routesPrefix = rootPrefix.endsWith("/") ? rootPrefix + "routes/" : rootPrefix + "/routes/";
        this.servicesPrefix = rootPrefix.endsWith("/") ? rootPrefix + "services/" : rootPrefix + "/services/";
    }

    /**
     * 启动监听器，开始监听路由和服务的变更
     * 分别创建路由watcher和服务watcher，并将它们添加到watchers列表中
     */
    public void start() {
        try {
            // 创建路由变更的watcher
            Watch.Watcher routeWatcher = watchClient.watch(bytes(routesPrefix),
                WatchOption.newBuilder().withPrefix(bytes(routesPrefix)).build(),
                new Watch.Listener() {
                    // 处理路由变更事件
                    @Override public void onNext(io.etcd.jetcd.watch.WatchResponse watchResponse) {
                        for (WatchEvent event : watchResponse.getEvents()) handleRouteEvent(event);
                    }
                    // 处理watcher错误
                    @Override public void onError(Throwable throwable) { log.error("route watch error", throwable); }
                    // 处理watcher完成
                    @Override public void onCompleted() { log.info("route watch completed"); }
                });
            watchers.add(routeWatcher);
        } catch (Exception e) { log.error("start route watcher failed", e); }

        try {
            // 创建服务实例变更的watcher
            Watch.Watcher svcWatcher = watchClient.watch(bytes(servicesPrefix),
                WatchOption.newBuilder().withPrefix(bytes(servicesPrefix)).build(),
                new Watch.Listener() {
                    // 处理服务实例变更事件
                    @Override public void onNext(io.etcd.jetcd.watch.WatchResponse watchResponse) {
                        for (WatchEvent event : watchResponse.getEvents()) handleServiceEvent(event);
                    }
                    // 处理watcher错误
                    @Override public void onError(Throwable throwable) { log.error("service watch error", throwable); }
                    // 处理watcher完成
                    @Override public void onCompleted() { log.info("service watch completed"); }
                });
            watchers.add(svcWatcher);
        } catch (Exception e) { log.error("start service watcher failed", e); }
    }

    /**
     * 处理路由变更事件
     * @param event watch事件，包含变更类型和相关信息
     */
    private void handleRouteEvent(WatchEvent event) {
        WatchEvent.EventType type = event.getEventType();
        String key = extractKey(event);
        if (key == null) return;
        // 处理路由添加或更新事件
        if (type == WatchEvent.EventType.PUT) {
            String val = extractValue(event);
            if (val == null) return;
            // 通知所有路由监听器
            routeListeners.forEach(l -> {
                try {
                    l.onRouteAddedOrUpdated(JSONUtil.toBean(val, com.selfLearning.domain.Route.class));
                } catch (Exception ex) { log.warn("route listener error", ex); }
            });
        } else if (type == WatchEvent.EventType.DELETE) {
            String id = key.substring(routesPrefix.length());
            routeListeners.forEach(l -> {
                try { l.onRouteDeleted(id); } catch (Exception ex) { log.warn("route listener error", ex); }
            });
        }
    }

/**
 * 处理服务事件的方法，根据事件类型执行不同的操作
 * @param event 监听到的事件对象
 */
    private void handleServiceEvent(WatchEvent event) {
    // 获取事件类型
        WatchEvent.EventType type = event.getEventType();
    // 从事件中提取键
        String key = extractKey(event);
    // 如果键为空，则直接返回
        if (key == null) return;
    // 解析实例键
        ParsedInstanceKey pik = parseInstanceKey(key);
    // 如果解析结果为空，则直接返回
        if (pik == null) return;
    // 处理PUT类型事件（服务实例添加）
        if (type == WatchEvent.EventType.PUT) {
        // 从事件中提取值
            String val = extractValue(event);
        // 如果值为空，则直接返回
            if (val == null) return;
        // 遍历所有服务监听器，通知实例添加事件
            serviceListeners.forEach(l -> {
                try { l.onInstanceAdded(pik.serviceId,JSONUtil.toBean(val, com.selfLearning.domain.Instance.class)); }
                catch (Exception ex) { log.warn("service listener error", ex); }
            });
        } else if (type == WatchEvent.EventType.DELETE) {
            serviceListeners.forEach(l -> {
                try { l.onInstanceRemoved(pik.serviceId, pik.instanceId); } catch (Exception ex) { log.warn("service listener error", ex); }
            });
        }
    }

    public void addRouteChangeListener(RouteChangeListener l) { routeListeners.add(l); }
    public void addServiceChangeListener(ServiceChangeListener l) { serviceListeners.add(l); }

    public void stop() {
        for (Watch.Watcher w : watchers) {
            try { if (w != null) w.close(); } catch (Exception e) { log.warn("close watcher error", e); }
        }
        watchers.clear();
    }

/**
 * 从WatchEvent事件中提取键值
 * @param event 监听事件对象，包含需要提取的键值信息
 * @return 返回提取的键值字符串，如果提取失败则返回null
 */
    private String extractKey(WatchEvent event) {
        try {
        // 检查事件键值和键值中的键是否不为空
            if (event.getKeyValue() != null && event.getKeyValue().getKey() != null)
            // 将键值转换为UTF-8编码的字符串并返回
                return event.getKeyValue().getKey().toString(StandardCharsets.UTF_8);
        } catch (Exception e) { log.warn("extractKey error", e); }
        return null;
    }

/**
 * 从WatchEvent事件中提取值
 * @param event WatchEvent事件对象，包含键值对信息
 * @return 提取出的字符串值，如果提取失败或值为空则返回null
 */
    private String extractValue(WatchEvent event) {
        try {
        // 检查事件是否有键值对，且值不为空
            if (event.getKeyValue() != null && event.getKeyValue().getValue() != null) {
            // 获取值的ByteSequence对象
                io.etcd.jetcd.ByteSequence val = event.getKeyValue().getValue();
            // 检查值是否为空，不为空则转换为UTF-8字符串返回
                if (!val.isEmpty()) return val.toString(StandardCharsets.UTF_8);
            }
        } catch (Exception e) { log.warn("extractValue error", e); }
        return null;
    }

/**
 * 将字符串转换为etcd的ByteSequence对象
 *
 * @param s 要转换的字符串
 * @return 转换后的ByteSequence对象，使用UTF-8编码
 */
    private static io.etcd.jetcd.ByteSequence bytes(String s) {
    // 使用UTF-8编码将字符串转换为ByteSequence对象
        return io.etcd.jetcd.ByteSequence.from(s, StandardCharsets.UTF_8);
    }

    private static class ParsedInstanceKey { String serviceId; String instanceId; ParsedInstanceKey(String s,String i){serviceId=s;instanceId=i;} }
    private ParsedInstanceKey parseInstanceKey(String key) {
        if (!key.startsWith(servicesPrefix)) return null;
        String suffix = key.substring(servicesPrefix.length());
        String[] parts = suffix.split("/", 3);
        if (parts.length < 3) return null;
        if (!"instances".equals(parts[1])) return null;
        return new ParsedInstanceKey(parts[0], parts[2]);
    }
}