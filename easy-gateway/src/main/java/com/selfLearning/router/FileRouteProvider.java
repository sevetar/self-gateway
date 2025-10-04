package com.selfLearning.router;

import com.selfLearning.config.GatewayProperties;
import com.selfLearning.domain.Route;

import java.util.List;
import java.util.stream.Collectors;

public class FileRouteProvider implements RouteProvider {

    private final GatewayProperties props;

    public FileRouteProvider(GatewayProperties props) {
        this.props = props;
    }

    @Override
    public List<Route> loadAll() {
        return props.getRoutes().stream().map(this::toDomainRoute).collect(Collectors.toList());
    }

    private Route toDomainRoute(GatewayProperties.FileRoute fr) {
        Route r = new Route();
        r.setId(fr.getId());
        r.setServiceId(fr.getId()); // 你可以保持 serviceId 与 id 相同或按需调整
        r.setPaths(fr.getPaths());
        r.setDirectUris(fr.getUri() == null ? List.of() : List.of(fr.getUri()));
        return r;
    }

    @Override
    public void watch(java.util.function.Consumer<RouteChangeEvent> callback) {
        // file 模式无需 watch；可选实现文件变更监听（WatchService）
    }

    @Override
    public void close() {
        // no-op
    }
}