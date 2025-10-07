package com.selfLearning.filter;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.FullHttpRequest;

import java.util.ArrayList;
import java.util.List;

public class GatewayFilterChain {

    private final List<GatewayFilter> filters = new ArrayList<>();
    private int index = 0;

    public GatewayFilterChain addFilter(GatewayFilter filter) {
        filters.add(filter);
        return this;
    }

    public void doFilter(FullHttpRequest request, ChannelHandlerContext ctx) {
        if (index < filters.size()) {
            GatewayFilter filter = filters.get(index++);
            filter.doFilter(request, ctx, this);
        }
    }
}