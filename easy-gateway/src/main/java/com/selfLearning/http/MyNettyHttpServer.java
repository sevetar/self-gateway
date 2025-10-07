package com.selfLearning.http;

import com.selfLearning.registry.InstanceRegistry;
import com.selfLearning.registry.RouteRegistry;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.PooledByteBufAllocator;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.epoll.EpollChannelOption;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;

public class MyNettyHttpServer {

    private final int port;
    private final RouteRegistry routeRegistry;
    private final InstanceRegistry instanceRegistry;
    public MyNettyHttpServer(int port, RouteRegistry routeRegistry, InstanceRegistry instanceRegistry) {
        this.port = port;
        this.routeRegistry = routeRegistry;
        this.instanceRegistry=instanceRegistry;
    }

/**
 * 启动Netty HTTP服务器的方法
 * 配置并启动一个基于Netty的HTTP服务器，设置线程组、通道选项和处理器
 */
    public void start() {
        // 创建 boss 线程组，用于接受客户端连接，设置线程数为2
        EventLoopGroup bossGroup = new NioEventLoopGroup(2);
        // 创建 worker 线程组，用于处理已接受的连接，设置线程数为16
        EventLoopGroup workerGroup = new NioEventLoopGroup(16);


        try {
            // 创建服务器引导对象，用于配置和启动服务器
            ServerBootstrap serverBootstrap = new ServerBootstrap();
            // 配置服务器选项
            serverBootstrap.option(ChannelOption.SO_BACKLOG, 128) // 设置TCP连接队列大小
                    .childOption(ChannelOption.TCP_NODELAY, true) // 禁用Nagle算法，减少延迟
                    .childOption(ChannelOption.SO_KEEPALIVE, true) // 开启TCP保活机制
                    .childOption(ChannelOption.SO_REUSEADDR, true) // 允许地址重用
                    .childOption(ChannelOption.SO_RCVBUF, 21*1024) // 设置接收缓冲区大小为21KB
                    .childOption(ChannelOption.SO_SNDBUF, 32*1024) // 设置发送缓冲区大小为32KB
                    .childOption(EpollChannelOption.SO_REUSEPORT, true) // 在Linux系统上启用端口重用
                    .childOption(ChannelOption.ALLOCATOR, PooledByteBufAllocator.DEFAULT); // 使用池化缓冲区分配器
            serverBootstrap.group(bossGroup, workerGroup).channel(NioServerSocketChannel.class)
                    .handler(new LoggingHandler(LogLevel.INFO))
                    .childHandler(new MyHttpInitializer(routeRegistry,instanceRegistry));

            Channel channel = serverBootstrap.bind(port).channel();
            System.out.println("开启netty http服务器，监听地址和端口为 http://127.0.0.1:" + port + '/');
            channel.closeFuture().sync();
        } catch (InterruptedException e) {
            e.printStackTrace();
        }finally {
            bossGroup.shutdownGracefully();
            workerGroup.shutdownGracefully();
        }
    }
}