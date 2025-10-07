//package com.selfLearning.registry;
//
//import com.selfLearning.spi.SpiLoader;
//
//public class RegistryFactory {
//
//    // SPI 动态加载
//    static {
//        SpiLoader.load(Registry.class);
//    }
//
//    /**
//     * 默认注册中心
//     */
//    private static final Registry DEFAULT_REGISTRY = new EtcdGatewayRegistry();
//
//    /**
//     * 获取实例
//     *
//     * @param key
//     * @return
//     */
//    public static Registry getInstance(String key) {
//        return SpiLoader.getInstance(Registry.class, key);
//    }
//
//
//
//}