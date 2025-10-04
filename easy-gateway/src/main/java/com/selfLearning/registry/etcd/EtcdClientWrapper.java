package com.selfLearning.registry.etcd;

import io.etcd.jetcd.Client;
import io.etcd.jetcd.KV;
import io.etcd.jetcd.Lease;
import io.etcd.jetcd.Watch;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;

@Slf4j
public class EtcdClientWrapper {

    private final String endpoints;
    private final long timeoutMillis;

    private Client client;
    @Getter
    private KV kvClient;
    @Getter private Lease leaseClient;
    @Getter private Watch watchClient;

    public EtcdClientWrapper(String endpoints, long timeoutMillis) {
        this.endpoints = endpoints;
        this.timeoutMillis = timeoutMillis;
    }

    public void init() {
        client = Client.builder()
                .endpoints(endpoints)
                .connectTimeout(Duration.ofMillis(timeoutMillis))
                .build();
        kvClient = client.getKVClient();
        leaseClient = client.getLeaseClient();
        watchClient = client.getWatchClient();
        log.info("EtcdClientWrapper init endpoints={}", endpoints);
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