package com.selfLearning.config;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class GatewayConfig {


    /**
     * 注册中心配置
     */
    private RegistryConfig registryConfig = new RegistryConfig();

}
