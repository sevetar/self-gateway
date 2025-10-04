package com.selfLearning.router;

import com.selfLearning.domain.Route;

import java.util.List;
import java.util.function.Consumer;

public interface RouteProvider {
    List<Route> loadAll();
    void watch(Consumer<RouteChangeEvent> callback); // 文件实现可 no-op
    void close();
}