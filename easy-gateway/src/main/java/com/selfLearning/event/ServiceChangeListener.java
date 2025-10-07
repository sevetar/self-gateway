package com.selfLearning.event;

import com.selfLearning.domain.Instance;

public interface ServiceChangeListener {
    void onInstanceAdded(String serviceId, Instance instance);
    void onInstanceUpdated(String serviceId, Instance instance);
    void onInstanceRemoved(String serviceId, String instanceId);
}