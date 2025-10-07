package com.selfLearning.config;

import com.selfLearning.domain.Route;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public class RouteMapper {
    public static Route fromFileRoute(GatewayProperties.FileRoute fr) {
        if (fr == null) return null;
        Route r = new Route();
        r.setId(fr.getId());
        r.setServiceId(fr.getId());
        // paths
        r.setPaths(fr.getPaths() == null ? Collections.emptyList() : fr.getPaths());

        // 把单一 uri 映射为 directUris 列表（支持 fileRoute 的旧配置）
        if (fr.getUri() != null && !fr.getUri().isBlank()) {
            r.setDirectUris(List.of(fr.getUri()));
        } else {
            r.setDirectUris(Collections.emptyList());
        }

        // predicates/filters 默认空 map (避免空指针)
        r.setPredicates(new LinkedHashMap<>());
        r.setFilters(new LinkedHashMap<>());

        // serviceId 留空（静态 route 没有 serviceId）
        r.setServiceId(null);
        return r;
    }

    public static List<Route> fromFileRoutes(List<GatewayProperties.FileRoute> fileRoutes) {
        if (fileRoutes == null) return Collections.emptyList();
        return fileRoutes.stream()
                .map(RouteMapper::fromFileRoute)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }
}
