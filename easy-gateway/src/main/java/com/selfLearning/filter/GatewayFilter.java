package com.selfLearning.filter;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.FullHttpRequest;

public interface GatewayFilter {
    void doFilter(FullHttpRequest request, ChannelHandlerContext ctx, GatewayFilterChain chain);
}