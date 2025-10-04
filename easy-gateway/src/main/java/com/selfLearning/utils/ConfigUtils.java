package com.selfLearning.utils;

import cn.hutool.core.util.StrUtil;
import cn.hutool.setting.dialect.Props;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.InputStream;
import java.util.Map;

public class ConfigUtils {

    public static <T> T loadConfig(Class<T> tClass, String prefix) {
        return loadConfig(tClass, prefix, "");
    }

    /**
     * 现在支持 application[-environment].yml | .yaml 优先，然后回退到 .properties
     *
     * @param tClass
     * @param prefix      支持嵌套，比如 "gateway.registry"
     * @param environment 可选，比如 "dev" -> application-dev.yml
     * @param <T>
     * @return
     */
    public static <T> T loadConfig(Class<T> tClass, String prefix, String environment) {
        String baseName = "application" + (StrUtil.isNotBlank(environment) ? "-" + environment : "");

        ClassLoader cl = Thread.currentThread().getContextClassLoader();

        // 1) 尝试 YAML（优先）
        String[] yamlNames = new String[]{baseName + ".yml", baseName + ".yaml"};
        ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());
        for (String yamlName : yamlNames) {
            try (InputStream is = cl.getResourceAsStream(yamlName)) {
                if (is == null) continue;
                // 解析为 Map
                Map<String, Object> root = yamlMapper.readValue(is, new TypeReference<Map<String, Object>>() {
                });
                if (root == null) continue;

                Map<String, Object> sub = extractSubMap(root, prefix);
                if (sub == null) {
                    // prefix 指定但找不到对应节点，继续尝试 properties
                    continue;
                }
                // 把子 Map 转成目标 Bean
                return yamlMapper.convertValue(sub, tClass);
            } catch (Exception e) {
                // YAML 解析出错则记录并继续回退到 properties
                System.err.println("Load yaml config failed for " + yamlName + ", fallback to properties. cause: " + e.getMessage());
            }
        }

        // 2) 回退到 properties（保持原有行为）
        try {
            Props props = new Props(baseName + ".properties"); // Hutool 从 classpath 加载
            return props.toBean(tClass, prefix);
        } catch (Exception e) {
            throw new RuntimeException("Load config failed for both yaml and properties: " + baseName, e);
        }
    }

    /**
     * 从 root Map 中按 prefix 路径取得子 Map
     * prefix 支持 "a.b.c" 形式；若 prefix 为空则返回 root（转换时会把整个 root 转成 bean）
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> extractSubMap(Map<String, Object> root, String prefix) {
        if (StrUtil.isBlank(prefix)) {
            // root 可能包含非 Map 的顶层属性，但 Jackson convertValue 能处理 map->bean
            return root;
        }
        String[] parts = prefix.split("\\.");
        Object cur = root;
        for (String p : parts) {
            if (!(cur instanceof Map)) {
                return null;
            }
            Map<String, Object> curMap = (Map<String, Object>) cur;
            if (!curMap.containsKey(p)) {
                return null;
            }
            cur = curMap.get(p);
        }
        if (cur instanceof Map) {
            return (Map<String, Object>) cur;
        }
        // 如果 prefix 对应的是一个单值（不是对象），无法转为 bean
        return null;
    }
}
