package com.selfLearning.registry;

import com.selfLearning.config.RegistryConfig;
import com.selfLearning.domain.Instance;
import com.selfLearning.domain.Route;
import com.selfLearning.model.ServiceMetaInfo;

import java.util.List;

public interface Registry {

    /**
     * 初始化
     */
    void init(RegistryConfig registryConfig);

    // ---------------- Route 相关 ----------------
    void putRoute(Route route) throws Exception;

    void deleteRoute(String routeId) throws Exception;

    List<Route> getAllRoutes();

    // ---------------- Service / Instance 相关 ----------------
    void registerInstance(String serviceId, Instance instance, long ttlSeconds) throws Exception;

    void unregisterInstance(String serviceId, String instanceId);

    List<Instance> discoverInstances(String serviceId);

    /**
     * 销毁
     */
    void destroy();
}