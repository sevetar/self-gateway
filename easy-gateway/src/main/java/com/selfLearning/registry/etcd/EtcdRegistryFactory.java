package com.selfLearning.registry.etcd;

import com.selfLearning.config.RegistryConfig;
import com.selfLearning.registry.Registry;
import com.selfLearning.registry.RegistryFactory; // 新接口
import io.etcd.jetcd.KV;
import io.etcd.jetcd.Lease;
import io.etcd.jetcd.Watch;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class EtcdRegistryFactory implements RegistryFactory {

    // 无参构造（SpiLoader 会通过反射 newInstance()）
    public EtcdRegistryFactory() {}

    @Override
    public Registry create(RegistryConfig registryConfig) {
        if (registryConfig == null) throw new IllegalArgumentException("registryConfig required");
        log.info("Creating EtcdGatewayRegistryFacade via factory with config: {}", registryConfig);

        String endpoints = registryConfig.getAddress() != null ? registryConfig.getAddress() : "http://localhost:2379";
        long timeoutMillis = registryConfig.getTimeout() != null ? registryConfig.getTimeout() : 10_000L;

        String rootPrefix = "/gateway/";
        long defaultTtlSeconds = 10L;

        // 1) Etcd client wrapper 初始化
        EtcdClientWrapper clientWrapper = new EtcdClientWrapper(endpoints, timeoutMillis,registryConfig.getUsername(),registryConfig.getPassword());
        clientWrapper.init();

        // 2) 获取底层 etcd 客户端
        KV kv = clientWrapper.getKvClient();
        Lease lease = clientWrapper.getLeaseClient();
        Watch watch = clientWrapper.getWatchClient();

        // 3) LeaseManager（带回调 holder）
        LeaseManager.RegrantCallback[] cbHolder = new LeaseManager.RegrantCallback[1];
        LeaseManager leaseManager = new LeaseManager(lease, 2, instanceKey -> {
            if (cbHolder[0] != null) cbHolder[0].regrantAndPut(instanceKey);
        });

        // 4) Route repository
        RouteRepository routeRepo = new RouteRepository(kv, rootPrefix);

        // 5) Service registry impl
        ServiceRegistryImpl serviceRegistry = new ServiceRegistryImpl(kv, leaseManager, rootPrefix, defaultTtlSeconds);
        cbHolder[0] = serviceRegistry::regrantAndPut;

        // 6) Watch manager and start watchers
        WatchManager watchManager = new WatchManager(watch, rootPrefix);
        watchManager.start();

        // 7) Create facade (implements Registry)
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
