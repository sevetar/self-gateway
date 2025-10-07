//package com.selfLearning;
//
//import com.selfLearning.config.GatewayConfig;
//import com.selfLearning.config.GatewayProperties;
//import com.selfLearning.config.RegistryConfig;
//import com.selfLearning.http.MyNettyHttpServer;
//import com.selfLearning.model.GatewayConstant;
//import com.selfLearning.registry.RegistryFactory;
//import com.selfLearning.registry.RegistryFactory;
//import com.selfLearning.utils.ConfigUtils;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.boot.ApplicationRunner;
//import org.springframework.boot.SpringApplication;
//import org.springframework.boot.autoconfigure.SpringBootApplication;
//import org.springframework.boot.context.properties.EnableConfigurationProperties;
//import org.springframework.context.annotation.Bean;
//
//import java.util.List;
//
//@Slf4j
//@SpringBootApplication
//@EnableConfigurationProperties(GatewayProperties.class) // 指定要绑定的配置类
//public class MyGatewayApplication {
//
//    public static void main(String[] args) {
//        SpringApplication.run(MyGatewayApplication.class, args);
//    }
//    // 用 ApplicationRunner 在 Spring Boot 启动后执行
//    @Bean
//    public ApplicationRunner runner(GatewayProperties gatewayProperties) {
//        return args -> {
//            //初始化注册中心
//            MyGatewayApplication.init();
//
//            int port = 8888;
//            log.info("Loaded routes from application.yml: {}", gatewayProperties.getRoutes());
//
//            new Thread(() -> {
//                MyNettyHttpServer server = new MyNettyHttpServer(port, gatewayProperties.getRoutes());
//                server.start();
//            }, "netty-gateway-thread").start();
//        };
//    }
//
//    private static volatile GatewayConfig gatewayConfig;
//
//    /**
//     * 框架初始化，支持传入自定义配置
//     *
//     * @param newGatewayConfig
//     */
//    public static void init(GatewayConfig newGatewayConfig) {
//        gatewayConfig = newGatewayConfig;
//        log.info("gateway init, config = {}", newGatewayConfig.toString());
//        // 注册中心初始化
//        RegistryConfig registryConfig = gatewayConfig.getRegistryConfig();
//        log.info("registry init, config = {}", registryConfig);
//        Registry registry = RegistryFactory.getInstance(registryConfig.getRegistry());
//        registry.init(registryConfig);
//        // 创建并注册 Shutdown Hook，JVM 退出时执行操作
//        Runtime.getRuntime().addShutdownHook(new Thread(registry::destroy));
//    }
//    /**
//     * 初始化
//     */
//    public static void init() {
//        GatewayConfig newGatewayConfig;
//        try {
//            newGatewayConfig = ConfigUtils.loadConfig(GatewayConfig.class, GatewayConstant.DEFAULT_CONFIG_PREFIX);
//        } catch (Exception e) {
//            // 配置加载失败，使用默认值
//            newGatewayConfig = new GatewayConfig();
//        }
//        init(newGatewayConfig);
//    }
//    /**
//     * 获取配置
//     *
//     * @return
//     */
//    public static GatewayConfig getGatewayConfig() {
//        if (gatewayConfig == null) {
//            synchronized (MyGatewayApplication.class) {
//                if (gatewayConfig == null) {
//                    init();
//                }
//            }
//        }
//        return gatewayConfig;
//    }
//
//
//
//
//
//}