package com.selfLearning.filter;

import com.selfLearning.domain.Route;
import com.selfLearning.registry.InstanceRegistry;
import com.selfLearning.registry.RouteRegistry;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.*;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class RouteMatchFilter implements GatewayFilter {

    private final RouteRegistry routeRegistry;
    private final InstanceRegistry instanceRegistry;

    public RouteMatchFilter(RouteRegistry routeRegistry, InstanceRegistry instanceRegistry) {
        this.routeRegistry = routeRegistry;
        this.instanceRegistry = instanceRegistry;
    }

    @Override
    public void doFilter(FullHttpRequest request, ChannelHandlerContext ctx, GatewayFilterChain chain) {
        String path = request.headers().get("parsed-path");
        if (path == null) path = request.uri();

        Route matched = matchRoute(path);
        if (matched == null) {
            log.warn("No route matched for {}", path);
            FullHttpResponse resp = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.NOT_FOUND);
            ctx.writeAndFlush(resp).addListener(ChannelFutureListener.CLOSE);
            return;
        }

        request.headers().set("matched-serviceId", matched.getServiceId());
        chain.doFilter(request, ctx);
    }

    private Route matchRoute(String path) {
        Route matchedRoute = null;
        int bestMatchLen = -1;
        for (Route route : routeRegistry.getAllRoutes()) {
            for (String pattern : route.getPaths()) {
                String prefix = pattern.endsWith("/**") ? pattern.substring(0, pattern.length() - 3) : pattern;
                if (!prefix.endsWith("/")) prefix = prefix + "/";
                String matchPath = path.endsWith("/") ? path : path + "/";
                if (matchPath.startsWith(prefix) && prefix.length() > bestMatchLen) {
                    bestMatchLen = prefix.length();
                    matchedRoute = route;
                }
            }
        }
        return matchedRoute;
    }
}