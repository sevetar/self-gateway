package com.selfLearning.registry.etcd;

import io.etcd.jetcd.*;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Slf4j
public class EtcdClientWrapper {

    private final String endpoints;
    private final long timeoutMillis;
    private final String username;
    private final String password;


    private Client client;
    @Getter
    private KV kvClient;
    @Getter private Lease leaseClient;
    @Getter private Watch watchClient;

    public EtcdClientWrapper(String endpoints, long timeoutMillis,String username, String password) {
        this.endpoints = endpoints;
        this.timeoutMillis = timeoutMillis;
        this.username=username;
        this.password=password;
    }

    public void init() {
        try {
            client = Client.builder()
                    .endpoints(endpoints)
                    .connectTimeout(Duration.ofMillis(timeoutMillis))
                    .user(ByteSequence.from(username, StandardCharsets.UTF_8))
                    .password(ByteSequence.from(password, StandardCharsets.UTF_8))
                    .build();

            kvClient = client.getKVClient();
            leaseClient = client.getLeaseClient();
            watchClient = client.getWatchClient();

            log.info("EtcdClientWrapper 初始化成功，连接 etcd server: {}", endpoints);
        } catch (Exception e) {
            log.error("EtcdClientWrapper 初始化失败，连接 etcd server 异常：{}", endpoints, e);
            throw new RuntimeException("EtcdClient 初始化失败：" + e.getMessage(), e);
        }
    }


    public void close() {
        log.info("closing EtcdClientWrapper");
        try {
            if (kvClient != null) kvClient.close();
            if (leaseClient != null) leaseClient.close();
            if (watchClient != null) watchClient.close();
            if (client != null) client.close();
        } catch (Exception e) {
            log.warn("error closing etcd client", e);
        }
    }
}