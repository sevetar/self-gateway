package com.selfLearning.router;

import java.util.List;

public interface HttpEndpointRouter {
    String getUrl(List<String> urlList);
}