package com.selfLearning.http;

import com.selfLearning.balance.LoadBalancer;
import com.selfLearning.config.NamedThreadFactory;
import com.selfLearning.domain.Instance;
import com.selfLearning.domain.Route;
import com.selfLearning.filter.*;
import com.selfLearning.registry.InstanceRegistry;
import com.selfLearning.registry.RouteRegistry;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.async.methods.SimpleHttpRequest;
import org.apache.hc.client5.http.async.methods.SimpleHttpResponse;
import org.apache.hc.client5.http.async.methods.SimpleRequestBuilder;
import org.apache.hc.client5.http.impl.async.CloseableHttpAsyncClient;
import org.apache.hc.client5.http.impl.async.HttpAsyncClients;
import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManager;
import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManagerBuilder;
import org.apache.hc.core5.concurrent.FutureCallback;
import org.apache.hc.core5.reactor.IOReactorConfig;
import org.apache.hc.core5.util.Timeout;

import java.net.URI;
import java.util.List;
import java.util.concurrent.*;

@Slf4j
public class HttpOutboundHandler {
    // 改为存储路由对象列表
    private RouteRegistry routeRegistry;
    private InstanceRegistry instanceRegistry;
    HttpResponseFilter responseFilter = new HeaderHttpHttpResponseFilter();
    private ThreadPoolExecutor proxyServicePool;
    private CloseableHttpAsyncClient httpClient;

    public HttpOutboundHandler(RouteRegistry routeRegistry,InstanceRegistry instanceRegistry) {
        this.routeRegistry = routeRegistry; // 新增：保存路由列表
        this.instanceRegistry = instanceRegistry;

        // 定义线程池
        int corePoolSize = Runtime.getRuntime().availableProcessors();
        long keepAliveTime = 1000;
        BlockingQueue<Runnable> workQueue = new ArrayBlockingQueue<>(2048);
        ThreadFactory threadFactory = new NamedThreadFactory("proxy-service");
        RejectedExecutionHandler handler = new ThreadPoolExecutor.CallerRunsPolicy();
        proxyServicePool = new ThreadPoolExecutor(corePoolSize, corePoolSize, keepAliveTime,
                TimeUnit.MILLISECONDS, workQueue, threadFactory, handler);

        // 配置异步 HTTP 客户端
        IOReactorConfig ioReactorConfig = IOReactorConfig.custom()
                .setSoTimeout(Timeout.ofMilliseconds(1000))
                .setIoThreadCount(corePoolSize)
                .setRcvBufSize(32 * 1024)
                .build();
        PoolingAsyncClientConnectionManager connManager = PoolingAsyncClientConnectionManagerBuilder.create()
                .setMaxConnTotal(40)
                .setMaxConnPerRoute(8)
                .build();
        httpClient = HttpAsyncClients.custom()
                .setIOReactorConfig(ioReactorConfig)
                .setConnectionManager(connManager)
                .setKeepAliveStrategy((response, context) -> Timeout.ofMilliseconds(6000))
                .build();
        httpClient.start();
    }

    public void handler(FullHttpRequest fullHttpRequest, ChannelHandlerContext ctx, HttpRequestFilter filter) {

        filter.filter(fullHttpRequest, ctx);
        //格式预处理
        String fullUri = fullHttpRequest.uri();
        String path = fullUri;
        try {
            URI uriObj = new URI(fullUri);
            path = uriObj.getPath(); // 只取路径部分
        }
        catch (Exception e) {
            log.warn("Invalid URI: {}", fullUri, e);
        }
        Route matchedRoute = null;
        int bestMatchLen = -1;
        // 路由匹配
        for (Route route : routeRegistry.getAllRoutes()) {
            for (String pattern : route.getPaths()) {
                String prefix = pattern;
                if (pattern.endsWith("/**")) {
                    prefix = pattern.substring(0, pattern.length() - 3);
                }
                if (!prefix.endsWith("/")) {
                    prefix = prefix + "/";
                }
                String matchPath = path.endsWith("/") ? path : path + "/";

                if (matchPath.startsWith(prefix) && prefix.length() > bestMatchLen) {
                    bestMatchLen = prefix.length();
                    matchedRoute = route;
                }
            }
        }


        if (matchedRoute != null && !matchedRoute.getDirectUris().isEmpty()) {
            String serviceId = matchedRoute.getServiceId();
            if (serviceId == null || serviceId.isBlank()) {
                serviceId = matchedRoute.getId(); // fallback 使用 route id
            }
            log.info("resolved serviceId for routing = {}", serviceId);
            List<Instance> instances = instanceRegistry.getInstances(serviceId);
            log.info("this is instanceRegistry.getInstances+{}",instances);


            if (instances == null || instances.isEmpty()) {
                log.error("No available instance for serviceId: {}", serviceId);
                FullHttpResponse resp = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.SERVICE_UNAVAILABLE);
                ctx.writeAndFlush(resp).addListener(ChannelFutureListener.CLOSE);
                return;
            }

            Instance selected = LoadBalancer.select(instances);
            String targetUri = selected.getUrl();  // Instance.getUrl()
            String url = targetUri.endsWith("/") ? targetUri.substring(0, targetUri.length() - 1) + fullUri : targetUri + fullUri;




            proxyServicePool.submit(() -> fetchhttpGet(fullHttpRequest, ctx, url));
        }else {
            // 路由未匹配到，返回 404
            FullHttpResponse resp = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.NOT_FOUND);
            ctx.writeAndFlush(resp).addListener(ChannelFutureListener.CLOSE);
        }


//        //发送-v1
//        if (matchedRoute != null && !matchedRoute.getDirectUris().isEmpty()) {
//            // 暂时取第一个 directUri
//            String targetUri = matchedRoute.getDirectUris().get(0);
//            String url = targetUri.endsWith("/")
//                    ? targetUri.substring(0, targetUri.length() - 1) + fullUri
//                    : targetUri + fullUri;
//            proxyServicePool.submit(() -> fetchhttpGet(fullHttpRequest, ctx, url));
//        } else {
//            // 路由未匹配到，返回 404
//            FullHttpResponse resp = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.NOT_FOUND);
//            ctx.writeAndFlush(resp).addListener(ChannelFutureListener.CLOSE);
//        }




    }
    public void handler(FullHttpRequest fullHttpRequest, ChannelHandlerContext ctx) {
    GatewayFilterChain chain = new GatewayFilterChain()
            .addFilter(new FormatPreprocessFilter())
            .addFilter(new RouteMatchFilter(routeRegistry, instanceRegistry))
            .addFilter(new HttpProxyFilter(instanceRegistry, proxyServicePool,httpClient));

    chain.doFilter(fullHttpRequest, ctx);
    }



    // 异步 HTTP GET 请求
    private void fetchhttpGet(FullHttpRequest fullHttpRequest, ChannelHandlerContext ctx, String url) {
        SimpleHttpRequest request = SimpleRequestBuilder.get(url).build();
        httpClient.execute(request, new FutureCallback<SimpleHttpResponse>() {
            @Override
            public void completed(SimpleHttpResponse simpleResponse) {
                try {
                    byte[] body = simpleResponse.getBodyBytes();
                    FullHttpResponse response = new DefaultFullHttpResponse(
                            HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.wrappedBuffer(body));
                    response.headers().set("Content-Type", "application/json");
                    response.headers().set("Content-Length", response.content().readableBytes());
                    // 响应头过滤
                    responseFilter.filter(response);
                    if (!HttpUtil.isKeepAlive(fullHttpRequest)) {
                        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
                    } else {
                        ctx.writeAndFlush(response);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    sendErrorResponse(ctx);
                }
            }
            @Override
            public void failed(Exception e) {
                e.printStackTrace();
                sendErrorResponse(ctx);
            }
            @Override
            public void cancelled() {
                sendErrorResponse(ctx);
            }
        });
    }

    private void sendErrorResponse(ChannelHandlerContext ctx) {
        FullHttpResponse resp = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.NO_CONTENT);
        ctx.writeAndFlush(resp).addListener(ChannelFutureListener.CLOSE);
    }
}




//    private void fetchhttpGet(FullHttpRequest fullHttpRequest, ChannelHandlerContext ctx, String url) {
//        MyOkHttpClient okHttpClient = new MyOkHttpClient();
//        FullHttpResponse response = null;
//        try {
//            String value = okHttpClient.testHttpGet(url);
//            response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.wrappedBuffer(value.getBytes("UTF-8")));
//
//            response.headers().set("Content-Type", "application/json");
//            response.headers().set("Content-Length", response.content().readableBytes());
//            responseFilter.filter(response);
//        } catch (Exception e) {
//            System.out.printf("处理异常" + e.getMessage());
//            response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.NO_CONTENT);
//        }finally {
//            if(fullHttpRequest != null){
//                if(!HttpUtil.isKeepAlive(fullHttpRequest)){
//                    ctx.write(response).addListener(ChannelFutureListener.CLOSE);
//                }else {
//                    //response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderNames.KEEP_ALIVE);
//                    ctx.write(response);
//                }
//            }
//            ctx.flush();
//        }
//    }


//同步方法
//    public void handler(FullHttpRequest fullHttpRequest, ChannelHandlerContext ctx, HttpRequestFilter filter){
//        filter.filter(fullHttpRequest, ctx);
//        MyOkHttpClient okHttpClient = new MyOkHttpClient();
//        FullHttpResponse response = null;
//        try {
//            String uri = fullHttpRequest.getUri();
//            String url = router.getUrl(this.urlList) + uri;
//            String value = okHttpClient.testHttpGet(url);
//            response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.wrappedBuffer(value.getBytes("UTF-8")));
//
////            String value = okHttpClient.testHttpGet(this.urlList.get(0));
////            response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.wrappedBuffer(value.getBytes("UTF-8")));
//
//            response.headers().set("Content-Type", "application/json");
//            response.headers().set("Content-Length", response.content().readableBytes());
//            responseFilter.filter(response);
//
//        } catch (Exception e) {
//            System.out.printf("处理异常" + e.getMessage());
//            response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.NO_CONTENT);
//        }finally {
//            if(fullHttpRequest != null){
//                if(!HttpUtil.isKeepAlive(fullHttpRequest)){
//                    ctx.write(response).addListener(ChannelFutureListener.CLOSE);
//                }else {
//                    response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderNames.KEEP_ALIVE);
//                    ctx.write(response);
//                }
//            }
//        }
//    }



