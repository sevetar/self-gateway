package com.selfLearning.balance;

import com.selfLearning.domain.Instance;
import com.selfLearning.spi.SpiLoader;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

import static com.selfLearning.spi.SpiLoader.getInstance;

@Slf4j
public class LoadBalancer {
    private static final String DEFAULT_STRATEGY = "round";
    static{
        SpiLoader.load(LoadBalanceStrategy.class);
    }

    public LoadBalancer() {}

    public static Instance select(List<Instance> instances, String strategy) {
        if (strategy == null || strategy.isEmpty()) {
            strategy = DEFAULT_STRATEGY;
        }
        LoadBalanceStrategy strategyImpl = getInstance(LoadBalanceStrategy.class, strategy);
        log.info("this is loading strategy: {}", strategy);
        return strategyImpl.select(instances);
    }

    public static Instance select(List<Instance> instances) {
        return select(instances, DEFAULT_STRATEGY);
    }
}
