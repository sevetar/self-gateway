package com.selfLearning.config;

import com.selfLearning.registry.RegistryKeys;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Data
@ConfigurationProperties(prefix = "gateway")
public class GatewayProperties {
    public enum Mode { FILE, REGISTRY }
    private Mode mode = Mode.FILE; // 网关模式，默认为FILE模式
    private List<FileRoute> routes = new ArrayList<>();
/**
 * 路由配置类，用于存储下游服务的路由信息
 * 使用@Data注解自动生成getter、setter等方法
 */
    @Data
    public static class FileRoute {
        private String id;         // 路由ID，用于唯一标识一个路由配置
        private String uri;        // 下游服务地址，指向实际服务的URL
        private List<String> paths; // 匹配的路径规则列表，用于匹配请求路径
    }


}
