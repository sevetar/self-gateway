package com.selfLearning.balance;

import com.selfLearning.domain.Instance;

import java.util.List;

public interface LoadBalanceStrategy {
    Instance select(List<Instance> instances);
}
