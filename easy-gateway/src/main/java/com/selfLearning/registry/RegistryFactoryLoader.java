package com.selfLearning.registry;

import com.selfLearning.spi.SpiLoader;
import lombok.extern.slf4j.Slf4j;

/**
 * SPI loader for RegistryFactory (the factory interface).
 * 负责加载实现 RegistryFactory 的工厂类（例如 EtcdRegistryFactory）
 */
@Slf4j
public class RegistryFactoryLoader {

    static {
        // 让 SpiLoader 去加载工厂接口对应的实现类映射
        SpiLoader.load(RegistryFactory.class);
    }

    public static RegistryFactory getFactory(String key) {
        return SpiLoader.getInstance(RegistryFactory.class, key);
    }

    public static Registry createRegistry(String key, com.selfLearning.config.RegistryConfig config) {
        RegistryFactory factory = getFactory(key);
        return factory.create(config);
    }
}
