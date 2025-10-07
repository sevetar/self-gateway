package com.selfLearning.domain;

import lombok.Data;

import java.util.List;
import java.util.Map;


@Data
public class Route {
    private String id;
    private String serviceId;
    private List<String> paths;
    private Map<String, Object> predicates;
    private Map<String, Object> filters;
    private List<String> directUris;

}