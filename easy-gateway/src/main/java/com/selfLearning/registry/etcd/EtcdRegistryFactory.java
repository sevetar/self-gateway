package com.selfLearning.registry.etcd;

import com.selfLearning.config.RegistryConfig;
import io.etcd.jetcd.KV;
import io.etcd.jetcd.Lease;
import io.etcd.jetcd.Watch;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class EtcdRegistryFactory {

    /**
     * 创建并返回一个已完整初始化的 EtcdGatewayRegistryFacade 实例
     */
    public static EtcdGatewayRegistryFacade create(RegistryConfig registryConfig) {
        if (registryConfig == null) throw new IllegalArgumentException("registryConfig required");
        log.info("Creating EtcdGatewayRegistryFacade via factory with config: {}", registryConfig);

        String endpoints = registryConfig.getAddress() != null ? registryConfig.getAddress() : "http://localhost:2379";
        long timeoutMillis = registryConfig.getTimeout() != null ? registryConfig.getTimeout() : 10_000L;

        // 默认 root prefix 与租约 TTL（可从 RegistryConfig 扩展）
        String rootPrefix = "/gateway/";
        long defaultTtlSeconds = 10L;

        // 1) Etcd client wrapper 初始化
        EtcdClientWrapper clientWrapper = new EtcdClientWrapper(endpoints, timeoutMillis);
        clientWrapper.init();

        // 2) 获取底层 etcd 客户端
        KV kv = clientWrapper.getKvClient();
        Lease lease = clientWrapper.getLeaseClient();
        Watch watch = clientWrapper.getWatchClient();

        // 3) LeaseManager（带回调 holder，以便 serviceRegistry 可赋回调）
        LeaseManager.RegrantCallback[] cbHolder = new LeaseManager.RegrantCallback[1];
        LeaseManager leaseManager = new LeaseManager(lease, 2, instanceKey -> {
            if (cbHolder[0] != null) cbHolder[0].regrantAndPut(instanceKey);
        });

        // 4) Route repository
        RouteRepository routeRepo = new RouteRepository(kv, rootPrefix);

        // 5) Service registry impl
        ServiceRegistryImpl serviceRegistry = new ServiceRegistryImpl(kv, leaseManager, rootPrefix, defaultTtlSeconds);
        // bind callback
        cbHolder[0] = serviceRegistry::regrantAndPut;

        // 6) Watch manager and start watchers
        WatchManager watchManager = new WatchManager(watch, rootPrefix);
        watchManager.start();

        // 7) Create facade with final fields injected
        EtcdGatewayRegistryFacade facade = new EtcdGatewayRegistryFacade(
                clientWrapper,
                routeRepo,
                leaseManager,
                serviceRegistry,
                watchManager,
                rootPrefix
        );

        log.info("EtcdGatewayRegistryFacade created by factory successfully, endpoints={}", endpoints);
        return facade;
    }
}
