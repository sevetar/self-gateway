package com.selfLearning.router;

import com.selfLearning.domain.Route;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RouteChangeEvent {

    public enum Type { ADDED, UPDATED, DELETED, FULL_RELOAD }

    private Type type;
    private Route route;
}