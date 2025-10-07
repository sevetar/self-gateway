package com.selfLearning.balance.impl;

import com.selfLearning.balance.LoadBalanceStrategy;
import com.selfLearning.domain.Instance;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class RoundRobinLoadBalanceStrategy implements LoadBalanceStrategy {

    private final AtomicInteger counter = new AtomicInteger(0);

    @Override
    public Instance select(List<Instance> instances) {
        if (instances == null || instances.isEmpty()) {
            return null;
        }
        int pos = Math.abs(counter.getAndIncrement() % instances.size());
        return instances.get(pos);
    }
}
