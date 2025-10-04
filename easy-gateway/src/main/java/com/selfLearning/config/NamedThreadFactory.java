package com.selfLearning.config;

import org.jetbrains.annotations.NotNull;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

public class NamedThreadFactory implements ThreadFactory {
    private final String prefixName;
    private final ThreadGroup threadGroup;
    private final boolean daemon;
    private final AtomicInteger threadNumber = new AtomicInteger(1);

    public NamedThreadFactory(String prefixName) {
        this(prefixName, false);
    }

    public NamedThreadFactory(String prefixName, boolean daemon) {
        this.prefixName = prefixName;
        this.daemon = daemon;
        // 直接使用当前线程的线程组即可
        this.threadGroup = Thread.currentThread().getThreadGroup();
    }

    @Override
    public Thread newThread(@NotNull Runnable r) {
        Thread t = new Thread(threadGroup, r, prefixName + "-thread-" + threadNumber.getAndIncrement());
        t.setDaemon(daemon);
        return t;
    }
}
