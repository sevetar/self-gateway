package com.selfLearning.registry;

import com.selfLearning.config.GatewayProperties;
import com.selfLearning.config.RouteMapper;
import com.selfLearning.domain.Route;
import com.selfLearning.event.RouteChangeListener;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本地路由仓库（运行时缓存）
 * 统一管理网关的所有路由，无论是来自文件配置还是注册中心
 */
@Slf4j
public class RouteRegistry implements RouteChangeListener {

    /**
     * key = routeId
     * value = Route
     */
    private final Map<String, Route> routes = new ConcurrentHashMap<>();

    /**
     * 初始化：从 yml 文件加载（File 模式）
     */
    public void initFromFileRoutes(List<GatewayProperties.FileRoute> fileRoutes) {
        List<Route> mapped = RouteMapper.fromFileRoutes(fileRoutes);
        for (Route r : mapped) {
            // 如果没有显式指定 serviceId，则使用 route.id 作为 serviceId 的默认值
            if (r.getServiceId() == null || r.getServiceId().isBlank()) {
                r.setServiceId(r.getId());
            }
            routes.put(r.getId(), r);
        }
        log.info("RouteRegistry initialized with {} file routes", routes.size());
    }


    /**
     * 初始化：从注册中心加载（Registry 模式）
     */
    public void initFromRegistry(List<Route> remoteRoutes) {
        for (Route r : remoteRoutes) {
            if (r.getServiceId() == null || r.getServiceId().isBlank()) {
                r.setServiceId(r.getId());
            }
            routes.put(r.getId(), r);
        }
        log.info("RouteRegistry initialized with {} registry routes", routes.size());
    }

    @Override
    public void onRouteAddedOrUpdated(Route route) {
        putRoute(route);
        log.info("this is routeRegistry's onRouteAddedOrUpdated method route:"+route);
    }

    @Override
    public void onRouteDeleted(String routeId) {
        deleteRoute(routeId);
    }
    /**
     * 新增或更新路由
     */
    public void putRoute(Route route) {
        if (route == null || route.getId() == null) {
            log.warn("Ignore null route or route without id");
            return;
        }
        routes.put(route.getId(), route);
        log.info("Route added/updated: {}", route.getId());
    }

    /**
     * 删除路由
     */
    public void deleteRoute(String routeId) {
        routes.remove(routeId);
        log.info("Route deleted: {}", routeId);
    }

    /**
     * 获取所有路由（转发匹配时用）
     */
    public List<Route> getAllRoutes() {
        return new ArrayList<>(routes.values());
    }

    /**
     * 按 ID 获取单个路由
     */
    public Route getRoute(String routeId) {
        return routes.get(routeId);
    }

    /**
     * 清空（一般用于刷新时）
     */
    public void clear() {
        routes.clear();
        log.info("RouteRegistry cleared");
    }
}