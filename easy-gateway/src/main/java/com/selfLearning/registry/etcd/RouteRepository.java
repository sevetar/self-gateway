package com.selfLearning.registry.etcd;

import cn.hutool.json.JSONUtil;
import com.selfLearning.domain.Route;
import io.etcd.jetcd.KV;
import io.etcd.jetcd.kv.GetResponse;
import io.etcd.jetcd.options.GetOption;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import lombok.extern.slf4j.Slf4j;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import io.etcd.jetcd.KV;
import io.etcd.jetcd.kv.GetResponse;
import io.etcd.jetcd.kv.PutResponse;
import io.etcd.jetcd.options.GetOption;
/**
 * 路由仓库类，用于管理路由数据的存储和检索
 * 使用etcd作为底层存储，提供路由的增删查功能
 */
@Slf4j
public class RouteRepository {
    // KV客户端，用于与etcd交互
    private final KV kv;
    // 路由数据的前缀，用于区分不同类型的键值对
    private final String routesPrefix;

    /**
     * 构造函数
     * @param kv etcd的KV客户端
     * @param rootPrefix 根前缀，用于构建路由前缀
     */
    public RouteRepository(KV kv, String rootPrefix) {
        this.kv = kv;
        // 确保routesPrefix格式正确，以"/"结尾
        this.routesPrefix = rootPrefix.endsWith("/") ? rootPrefix + "routes/" : rootPrefix + "/routes/";
    }

    /**
     * 存储路由信息
     * @param route 要存储的路由对象
     * @throws Exception 存储过程中可能出现的异常
     */
    public void putRoute(Route route) throws Exception {
        String key = routesPrefix + route.getId();
        String value = JSONUtil.toJsonStr(route);
        kv.put(bytes(key), bytes(value)).get();
        log.info("putRoute {} -> {}", key, value);
    }

    /**
     * 根据路由ID删除路由信息
     * @param routeId 要删除的路由ID
     * @throws Exception 删除过程中可能出现的异常
     */
    public void deleteRoute(String routeId) throws Exception {
        String key = routesPrefix + routeId;
        kv.delete(bytes(key)).get();
        log.info("deleteRoute {}", key);
    }

    /**
     * 获取所有路由信息
     * @return 路由列表，如果获取失败则返回空列表
     */
    public List<Route> getAllRoutes() {
        try {
            // 设置获取选项，指定前缀
            GetOption option = GetOption.newBuilder().withPrefix(bytes(routesPrefix)).build();
            GetResponse resp = kv.get(bytes(routesPrefix), option).get();
            // 将获取的键值对转换为Route对象列表
            return resp.getKvs().stream()
                    .map(kv -> JSONUtil.toBean(kv.getValue().toString(StandardCharsets.UTF_8), Route.class))
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("getAllRoutes fail", e);
            return Collections.emptyList();
        }
    }

    /**
     * 将字符串转换为ByteSequence
     * @param s 要转换的字符串
     * @return ByteSequence对象
     */
    private static io.etcd.jetcd.ByteSequence bytes(String s) {
        return io.etcd.jetcd.ByteSequence.from(s, StandardCharsets.UTF_8);
    }
}