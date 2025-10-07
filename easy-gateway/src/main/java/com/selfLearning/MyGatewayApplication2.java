package com.selfLearning;

import com.selfLearning.balance.LoadBalancer;
import com.selfLearning.config.GatewayConfig;
import com.selfLearning.config.GatewayProperties;
import com.selfLearning.config.RegistryConfig;
import com.selfLearning.domain.Instance;
import com.selfLearning.domain.Route;
import com.selfLearning.http.MyNettyHttpServer;
import com.selfLearning.model.GatewayConstant;
import com.selfLearning.registry.InstanceRegistry;
import com.selfLearning.registry.Registry;
import com.selfLearning.registry.RegistryFactoryLoader;
import com.selfLearning.registry.etcd.EtcdGatewayRegistryFacade;
import com.selfLearning.registry.RouteRegistry;
import com.selfLearning.utils.ConfigUtils;
import com.selfLearning.utils.SpringContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

import java.util.List;

@Slf4j
@SpringBootApplication
@EnableConfigurationProperties(GatewayProperties.class)
public class MyGatewayApplication2 {

    public static void main(String[] args) {
        SpringApplication.run(MyGatewayApplication2.class, args);
    }

    @Bean
    public RouteRegistry routeRegistry() {
        return new RouteRegistry();
    }

    @Bean
    public InstanceRegistry instanceRegistry() {
        return new InstanceRegistry();
    }


    @Bean
    public ApplicationRunner runner(GatewayProperties gatewayProperties, RouteRegistry routeRegistry,InstanceRegistry instanceRegistry) {
        return args -> {
            int port = 8888;
            LoadBalancer loadBalancer = new LoadBalancer();
            if (gatewayProperties.getMode() == GatewayProperties.Mode.FILE) {
                routeRegistry.initFromFileRoutes(gatewayProperties.getRoutes());
                // FILE 模式：直接加载静态路由
                //log.info("Gateway running in FILE mode. Loaded routes: {}", gatewayProperties.getRoutes());
                log.info("this is new part of route: " + routeRegistry.getAllRoutes());

                //转换file模式的实例
                instanceRegistry.initFromRoutes(routeRegistry.getAllRoutes());

                new Thread(() -> {
                    MyNettyHttpServer server = new MyNettyHttpServer(port, routeRegistry,instanceRegistry);
                    server.start();
                }, "netty-gateway-thread").start();

            }
            else if (gatewayProperties.getMode() == GatewayProperties.Mode.REGISTRY) {
                GatewayConfig gatewayConfig = getGatewayConfig();
                RegistryConfig registryConfig = gatewayConfig.getRegistryConfig();
                // 通过 SPI 加载工厂并创建 registry（factory.create 已经做好初始化）
                Registry registry = RegistryFactoryLoader.createRegistry(registryConfig.getRegistry(), registryConfig);
                log.info("Gateway running in REGISTRY mode. Registry: {}", registryConfig);
                // 加载本地 file routes fallback
                routeRegistry.initFromFileRoutes(gatewayProperties.getRoutes());
                log.info("Loaded {} routes from local file (fallback)", routeRegistry.getAllRoutes().size());
                // 从注册中心拉取全量路由并覆盖（registry 优先）
                List<Route> remoteRoutes = registry.getAllRoutes();
                if (remoteRoutes != null && !remoteRoutes.isEmpty()) {
                    routeRegistry.initFromRegistry(remoteRoutes);
                }
                log.info("After registry sync, total routes: {}", routeRegistry.getAllRoutes().size());
//                InstanceRegistry instanceRegistry = SpringContext.getBean(InstanceRegistry.class);
                // 1) 根据 route 列表从 registry 拉取对应 service 的实例做全量初始化（fallback）
                for (Route r : routeRegistry.getAllRoutes()) {
                    String sid = r.getServiceId();
                    if (sid == null) continue;
                    try {
                        List<Instance> insts = registry.discoverInstances(sid);
                        log.info("this is registry insts: " + insts);
                        if (insts != null && !insts.isEmpty()) {
                            instanceRegistry.initFromRegistry(sid, insts);
                        }
                    } catch (Exception e) {
                        log.warn("failed to discover instances for service {}, {}", sid, e.getMessage());
                    }
                }
                log.info("Initial instance sync complete.");

                // 2) 注册动态监听
                if (registry instanceof EtcdGatewayRegistryFacade) {
                    ((EtcdGatewayRegistryFacade) registry).addServiceChangeListener(instanceRegistry);
                    log.info("InstanceRegistry registered as listener to EtcdFacade");

                    ((EtcdGatewayRegistryFacade) registry).addRouteChangeListener(routeRegistry);
                    log.info("RouteRegistry registered as listener to EtcdFacade");
                }



                // 启动 Netty 网关（传入 routeRegistry）
                new Thread(() -> {
                    MyNettyHttpServer server = new MyNettyHttpServer(port, routeRegistry,instanceRegistry);
                    server.start();
                }, "netty-gateway-thread").start();

                // 注册 shutdown hook
                Runtime.getRuntime().addShutdownHook(new Thread(registry::destroy));

            }
        };
    }

    private static volatile GatewayConfig gatewayConfig;

    public static void init(GatewayConfig newGatewayConfig) {
        gatewayConfig = newGatewayConfig;
        log.info("gateway init, config = {}", newGatewayConfig);
    }

    public static void init() {
        GatewayConfig newGatewayConfig;
        try {
            newGatewayConfig = ConfigUtils.loadConfig(GatewayConfig.class, GatewayConstant.DEFAULT_CONFIG_PREFIX);
        } catch (Exception e) {
            newGatewayConfig = new GatewayConfig();
        }
        init(newGatewayConfig);
    }

    public static GatewayConfig getGatewayConfig() {
        if (gatewayConfig == null) {
            synchronized (MyGatewayApplication2.class) {
                if (gatewayConfig == null) {
                    init();
                }
            }
        }
        return gatewayConfig;
    }
}
