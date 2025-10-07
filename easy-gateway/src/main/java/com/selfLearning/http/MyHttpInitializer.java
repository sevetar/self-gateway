package com.selfLearning.http;

import com.selfLearning.registry.InstanceRegistry;
import com.selfLearning.registry.RouteRegistry;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;

/**
 * 自定义HTTP初始化器类，继承自ChannelInitializer
 * 用于初始化SocketChannel的管道(ChannelPipeline)
 */
public class MyHttpInitializer extends ChannelInitializer<SocketChannel> {

    // 存储URL列表的成员变量
    private final RouteRegistry routeRegistry;

    private final InstanceRegistry instanceRegistry;

    /**
     * 构造函数，接收URL列表参数
     * @param urlList URL列表，用于后续处理
     */
    public MyHttpInitializer(RouteRegistry routeRegistry, InstanceRegistry instanceRegistry){
        this.routeRegistry = routeRegistry;
        this.instanceRegistry=instanceRegistry;
    }

    /**
     * 初始化SocketChannel的方法
     * @param socketChannel 要初始化的SocketChannel实例
     * @throws Exception 可能抛出的异常
     */
    @Override
    protected void initChannel(SocketChannel socketChannel) throws Exception {
        // 获取Channel的管道
        ChannelPipeline pipeline = socketChannel.pipeline();
        // 添加HTTP编解码器
        pipeline.addLast(new HttpServerCodec());
        // 添加HTTP对象聚合器，设置最大聚合内容大小为1MB
        pipeline.addLast(new HttpObjectAggregator(1024*1024));
        // 添加自定义的HTTP处理器，传入URL列表
        pipeline.addLast(new MyHttpHandler(routeRegistry,instanceRegistry));
    }
}