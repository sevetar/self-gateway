package com.selfLearning.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;


@Data
@NoArgsConstructor
@AllArgsConstructor
public class Instance {
    private String id;
    private String host;
    private int port;
    private int weight = 100;
    private Map<String, String> meta;

    public String getUrl() {
        return "http://" + host + ":" + port;
    }

}