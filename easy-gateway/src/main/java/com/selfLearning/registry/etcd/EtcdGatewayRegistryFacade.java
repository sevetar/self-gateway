package com.selfLearning.registry.etcd;

import com.selfLearning.config.RegistryConfig;
import com.selfLearning.domain.Instance;
import com.selfLearning.domain.Route;
import com.selfLearning.registry.Registry;
import io.etcd.jetcd.KV;
import io.etcd.jetcd.Lease;
import io.etcd.jetcd.Watch;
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

/**
 * EtcdGatewayRegistryFacade构造函数，用于初始化ETCD网关注册表外观
 *
 * @param endpoints ETCD服务端点地址
 * @param timeoutMillis 超时时间（毫秒）
 * @param rootPrefix 根前缀路径
 * @param defaultTtlSeconds 默认TTL（生存时间）秒数
 */
    public EtcdGatewayRegistryFacade(String endpoints, long timeoutMillis, String rootPrefix, long defaultTtlSeconds) {
    // 确保rootPrefix以"/"结尾
        this.rootPrefix = rootPrefix.endsWith("/") ? rootPrefix : rootPrefix + "/";
    // 初始化ETCD客户端包装器
        this.clientWrapper = new EtcdClientWrapper(endpoints, timeoutMillis);
        clientWrapper.init();

    // 获取ETCD客户端的KV、Lease和Watch客户端
        KV kv = clientWrapper.getKvClient();
        Lease lease = clientWrapper.getLeaseClient();
        Watch watch = clientWrapper.getWatchClient();


        LeaseManager.RegrantCallback[] cbHolder = new LeaseManager.RegrantCallback[1];
        this.leaseManager = new LeaseManager(lease, 2, instanceKey -> {
            if (cbHolder[0] != null) cbHolder[0].regrantAndPut(instanceKey);
        });

        this.routeRepo = new RouteRepository(kv, rootPrefix);
        this.serviceRegistry = new ServiceRegistryImpl(kv, leaseManager, rootPrefix, defaultTtlSeconds);
        // bind real callback
        cbHolder[0] = serviceRegistry::regrantAndPut;

        this.watchManager = new WatchManager(watch, rootPrefix);
        this.watchManager.start();
    }

    @Override
    public void init(RegistryConfig registryConfig) {
        // if you need to support external init, you can wire EtcdClientWrapper via DI and remove clientWrapper.init() above
    }

    @Override public void putRoute(Route route) throws Exception { routeRepo.putRoute(route); }
    @Override public void deleteRoute(String routeId) throws Exception { routeRepo.deleteRoute(routeId); }
    @Override public List<Route> getAllRoutes() { return routeRepo.getAllRoutes(); }
    @Override public void registerInstance(String serviceId, Instance instance, long ttlSeconds) throws Exception {
        serviceRegistry.registerInstance(serviceId, instance, ttlSeconds);
    }
    @Override public void unregisterInstance(String serviceId, String instanceId) { serviceRegistry.unregisterInstance(serviceId, instanceId); }
    @Override public List<Instance> discoverInstances(String serviceId) { return serviceRegistry.discoverInstances(serviceId); }

    @Override
    public void destroy() {
        log.info("destroy EtcdGatewayRegistryFacade");
        watchManager.stop();
        serviceRegistry.shutdown();
        leaseManager.shutdown();
        clientWrapper.close();
    }
}