package com.selfLearning.registry.etcd;

import com.selfLearning.config.RegistryConfig;
import com.selfLearning.domain.Instance;
import com.selfLearning.domain.Route;
import com.selfLearning.event.RouteChangeListener;
import com.selfLearning.event.ServiceChangeListener;
import com.selfLearning.registry.Registry;
import io.etcd.jetcd.KV;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Slf4j
public class EtcdGatewayRegistryFacade implements Registry {

    private final EtcdClientWrapper clientWrapper;
    private final RouteRepository routeRepo;
    private final LeaseManager leaseManager;
    private final ServiceRegistryImpl serviceRegistry;
    private final WatchManager watchManager;
    private final String rootPrefix;

    // 构造器注入（由工厂调用）
    public EtcdGatewayRegistryFacade(
            EtcdClientWrapper clientWrapper,
            RouteRepository routeRepo,
            LeaseManager leaseManager,
            ServiceRegistryImpl serviceRegistry,
            WatchManager watchManager,
            String rootPrefix) {
        this.clientWrapper = clientWrapper;
        this.routeRepo = routeRepo;
        this.leaseManager = leaseManager;
        this.serviceRegistry = serviceRegistry;
        this.watchManager = watchManager;
        this.rootPrefix = rootPrefix;
    }

    /**
     * Registry 接口要求的方法 —— 因为工厂已完成初始化，这里保持幂等或 noop
     */
    @Override
    public void init(RegistryConfig registryConfig) {
        // 已由工厂初始化，保留空实现或仅记录日志（保持兼容）
        log.info("EtcdGatewayRegistryFacade.init() called but components already initialized by factory. config={}", registryConfig);
    }

    public void addRouteChangeListener(RouteChangeListener listener) {
        if (listener == null) return;
        this.watchManager.addRouteChangeListener(listener);
        log.info("addRouteChangeListener registered: {}", listener.getClass().getName());
    }

    @Override
    public void putRoute(Route route) throws Exception {
        routeRepo.putRoute(route);
    }

    @Override
    public void deleteRoute(String routeId) throws Exception {
        routeRepo.deleteRoute(routeId);
    }

    @Override
    public List<Route> getAllRoutes() {
        return routeRepo.getAllRoutes();
    }

    public void addServiceChangeListener(ServiceChangeListener listener) {
        if (listener == null) return;
        this.watchManager.addServiceChangeListener(listener);
        log.info("ServiceChangeListener registered: {}", listener.getClass().getName());
    }

    @Override
    public void registerInstance(String serviceId, Instance instance, long ttlSeconds) throws Exception {
        serviceRegistry.registerInstance(serviceId, instance, ttlSeconds);
    }

    @Override
    public void unregisterInstance(String serviceId, String instanceId) {
        serviceRegistry.unregisterInstance(serviceId, instanceId);
    }

    @Override
    public List<Instance> discoverInstances(String serviceId) {
        return serviceRegistry.discoverInstances(serviceId);
    }

    @Override
    public void destroy() {
        log.info("destroy EtcdGatewayRegistryFacade");
        try {
            if (watchManager != null) watchManager.stop();
        } catch (Exception e) { log.warn("watchManager.stop failed", e); }
        try {
            if (serviceRegistry != null) serviceRegistry.shutdown();
        } catch (Exception e) { log.warn("serviceRegistry.shutdown failed", e); }
        try {
            if (leaseManager != null) leaseManager.shutdown();
        } catch (Exception e) { log.warn("leaseManager.shutdown failed", e); }
        try {
            if (clientWrapper != null) clientWrapper.close();
        } catch (Exception e) { log.warn("clientWrapper.close failed", e); }
    }
}
