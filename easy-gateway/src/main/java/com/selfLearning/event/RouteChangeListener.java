package com.selfLearning.event;

import com.selfLearning.domain.Route;

public interface RouteChangeListener {
    void onRouteAddedOrUpdated(Route route);
    void onRouteDeleted(String routeId);
}
