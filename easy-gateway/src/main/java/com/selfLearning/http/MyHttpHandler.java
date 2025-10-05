package com.selfLearning.http;

import com.selfLearning.client.MyOkHttpClient;
import com.selfLearning.config.GatewayProperties;
import com.selfLearning.filter.HeaderHttpHttpRequestFilter;
import com.selfLearning.filter.HttpRequestFilter;
import com.selfLearning.router.RouteRegistry;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.*;

import java.util.List;

/**
 * 自定义HTTP处理器，继承自ChannelInboundHandlerAdapter
 * 用于处理HTTP请求和响应
 */
public class MyHttpHandler extends ChannelInboundHandlerAdapter {

    /**
     * 存储URL列表
     */
//    private List<String> urlList;
    private  RouteRegistry routeRegistry;

    /**
     * HTTP出站处理器，用于处理HTTP请求的转发
     */
    private HttpOutboundHandler httpOutboundHandler;

    /**
     * HTTP请求过滤器，用于处理请求头
     */
    HttpRequestFilter httpRequestFilter = new HeaderHttpHttpRequestFilter();

    /**
     * 构造函数，初始化URL列表
     */
    public MyHttpHandler(RouteRegistry routeRegistry){
        this.routeRegistry = routeRegistry;
        this.httpOutboundHandler = new HttpOutboundHandler(routeRegistry);
    }

    /**
     * 当读取操作完成时调用，刷新缓冲区
     * @param ctx 通道处理器上下文
     */
    @Override
    public void channelReadComplete(ChannelHandlerContext ctx) {
        ctx.flush();
    }

    /**
     * 当捕获到异常时调用，打印异常堆栈并关闭通道
     * @param ctx 通道处理器上下文
     * @param cause 捕获的异常
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        cause.printStackTrace();
        ctx.close();
    }


    /**
     * 当接收到消息时调用，处理HTTP请求
     * @param ctx 通道处理器上下文
     * @param msg 接收到的消息
     * @throws Exception 可能抛出的异常
     */
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        // 将接收到的消息转换为完整的HTTP请求
        FullHttpRequest fullHttpRequest = (FullHttpRequest) msg;
        String uri = fullHttpRequest.getUri();
        // 注释掉的测试代码，用于处理特定URI的请求
//        if("/test".equals(uri)){
//            handlerTest(ctx, fullHttpRequest, "hello lcl");
//        }else {
//            handlerTest(ctx, fullHttpRequest, "hello other");
//        }
        // 使用HTTP出站处理器处理请求
        httpOutboundHandler.handler(fullHttpRequest, ctx, httpRequestFilter);
        // 注释掉的代码，用于传递消息到下一个处理器
//        ctx.fireChannelRead(msg);
    }


    /**
     * 处理测试请求的方法
     * @param ctx 通道处理器上下文
     * @param fullHttpRequest 完整的HTTP请求
     * @param body 响应体内容
     */
//    private void handlerTest(ChannelHandlerContext ctx, FullHttpRequest fullHttpRequest, String body) {
//        // 创建自定义的HTTP客户端
//        MyOkHttpClient okHttpClient = new MyOkHttpClient();
//        FullHttpResponse response = null;
//
//
//        try {
//            // 发送HTTP GET请求并获取响应
//            String value = okHttpClient.testHttpGet(this.routes.get(0)) + body;
//            // 创建HTTP响应对象
//            response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.wrappedBuffer(value.getBytes("UTF-8")));
//            // 设置响应头
//            response.headers().set("Content-Type", "application/json");
//            response.headers().set("Content-Length", response.content().readableBytes());
//        } catch (Exception e) {
//            // 处理异常，创建无内容的响应
//            System.out.printf("处理异常" + e.getMessage());
//            response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.NO_CONTENT);
//        }finally {
//            // 如果请求不为空，则处理响应
//            if(fullHttpRequest != null){
//                // 根据HTTP连接决定是否保持连接
//                if(!HttpUtil.isKeepAlive(fullHttpRequest)){
//                    ctx.write(response).addListener(ChannelFutureListener.CLOSE);
//                }else {
//                    response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderNames.KEEP_ALIVE);
//                    ctx.write(response);
//                }
//            }
//        }
//    }
}