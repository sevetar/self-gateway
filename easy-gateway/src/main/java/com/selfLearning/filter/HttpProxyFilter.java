package com.selfLearning.filter;

import com.selfLearning.balance.LoadBalancer;
import com.selfLearning.domain.Instance;
import com.selfLearning.registry.InstanceRegistry;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.async.methods.SimpleHttpRequest;
import org.apache.hc.client5.http.async.methods.SimpleHttpResponse;
import org.apache.hc.client5.http.async.methods.SimpleRequestBuilder;
import org.apache.hc.client5.http.impl.async.CloseableHttpAsyncClient;
import org.apache.hc.core5.concurrent.FutureCallback;
import org.apache.hc.core5.util.Timeout;

import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * 最后一环：HTTP代理过滤器
 * - 从 matched-serviceId 获取服务实例
 * - 负载均衡选择
 * - 代理请求转发
 */
@Slf4j
public class HttpProxyFilter implements GatewayFilter {

    private final InstanceRegistry instanceRegistry;
    private final ExecutorService proxyServicePool;
    private final CloseableHttpAsyncClient httpClient;
    private final HttpResponseFilter responseFilter = new HeaderHttpHttpResponseFilter();

    public HttpProxyFilter(InstanceRegistry instanceRegistry, ExecutorService proxyServicePool, CloseableHttpAsyncClient httpClient) {
        this.instanceRegistry = instanceRegistry;
        this.proxyServicePool = proxyServicePool;
        this.httpClient = httpClient;
    }

    @Override
    public void doFilter(FullHttpRequest request, ChannelHandlerContext ctx, GatewayFilterChain chain) {
        String serviceId = request.headers().get("matched-serviceId");
        if (serviceId == null) {
            sendError(ctx, HttpResponseStatus.INTERNAL_SERVER_ERROR, "Missing serviceId");
            return;
        }

        List<Instance> instances = instanceRegistry.getInstances(serviceId);
        if (instances == null || instances.isEmpty()) {
            sendError(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, "No instance found for serviceId " + serviceId);
            return;
        }

        Instance selected = LoadBalancer.select(instances);
        String targetUrl = selected.getUrl() + request.uri();
        log.info("[ProxyFilter] Proxying request to {}", targetUrl);

        proxyServicePool.submit(() -> fetchHttpGet(request, ctx, targetUrl));
    }

    /**
     * 异步转发请求（HTTP GET）
     */
    private void fetchHttpGet(FullHttpRequest fullHttpRequest, ChannelHandlerContext ctx, String url) {
        try {
            SimpleHttpRequest proxyReq = SimpleRequestBuilder.get(url)
                    .setHeader("X-Gateway-Proxy", "SelfLearningGateway")
                    .build();

            httpClient.execute(proxyReq, new FutureCallback<SimpleHttpResponse>() {
                @Override
                public void completed(SimpleHttpResponse proxyResp) {
                    try {
                        byte[] body = proxyResp.getBodyBytes();
                        FullHttpResponse response = new DefaultFullHttpResponse(
                                HttpVersion.HTTP_1_1,
                                HttpResponseStatus.valueOf(proxyResp.getCode()),
                                Unpooled.wrappedBuffer(body)
                        );

                        // ✅ 拷贝响应头
                        for (org.apache.hc.core5.http.Header header : proxyResp.getHeaders()) {
                            response.headers().set(header.getName(), header.getValue());
                        }
                        response.headers().set("Content-Length", response.content().readableBytes());

                        // 响应过滤器（例如添加统一Header）
                        responseFilter.filter(response);

                        boolean keepAlive = HttpUtil.isKeepAlive(fullHttpRequest);
                        if (!keepAlive) {
                            ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
                        } else {
                            response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.KEEP_ALIVE);
                            ctx.writeAndFlush(response);
                        }
                    } catch (Exception e) {
                        log.error("Error building proxy response", e);
                        sendError(ctx, HttpResponseStatus.BAD_GATEWAY, e.getMessage());
                    }
                }

                @Override
                public void failed(Exception ex) {
                    log.error("Proxy request failed: {}", ex.getMessage());
                    sendError(ctx, HttpResponseStatus.GATEWAY_TIMEOUT, ex.getMessage());
                }

                @Override
                public void cancelled() {
                    sendError(ctx, HttpResponseStatus.BAD_GATEWAY, "Proxy request cancelled");
                }
            });
        } catch (Exception e) {
            log.error("Error in fetchHttpGet", e);
            sendError(ctx, HttpResponseStatus.INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }


    private void sendError(ChannelHandlerContext ctx, HttpResponseStatus status, String message) {
        FullHttpResponse resp = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1,
                status,
                Unpooled.wrappedBuffer(("{\"error\":\"" + message + "\"}").getBytes())
        );
        resp.headers().set("Content-Type", "application/json");
        ctx.writeAndFlush(resp).addListener(ChannelFutureListener.CLOSE);
    }
}
