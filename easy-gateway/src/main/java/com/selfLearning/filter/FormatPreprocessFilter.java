package com.selfLearning.filter;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.FullHttpRequest;
import lombok.extern.slf4j.Slf4j;

import java.net.URI;

@Slf4j
public class FormatPreprocessFilter implements GatewayFilter {
    @Override
    public void doFilter(FullHttpRequest request, ChannelHandlerContext ctx, GatewayFilterChain chain) {
        String fullUri = request.uri();
        try {
            URI uriObj = new URI(fullUri);
            request.headers().set("parsed-path", uriObj.getPath());
        } catch (Exception e) {
            log.warn("Invalid URI: {}", fullUri, e);
        }
        chain.doFilter(request, ctx);
    }
}