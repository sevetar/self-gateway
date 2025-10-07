package com.selfLearning.registry;

import com.selfLearning.config.RegistryConfig;

/**
 * SPI 工厂接口 — SPI 文件中注册的是实现此接口的工厂类（例如 EtcdRegistryFactory）
 * 工厂负责根据 RegistryConfig 创建并返回一个已初始化的 Registry 实例（Facade）
 */
public interface RegistryFactory {
    /**
     * 创建并返回一个已初始化的 Registry（通常是一个 Facade 实例）
     *
     * @param registryConfig 配置
     * @return Registry 实例 (非 null)
     */
    Registry create(RegistryConfig registryConfig);
}
