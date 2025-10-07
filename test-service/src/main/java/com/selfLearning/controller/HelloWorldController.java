package com.selfLearning.controller;


import com.selfLearning.annotation.RateLimit;
import io.lettuce.core.dynamic.annotation.Param;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


@RestController
public class HelloWorldController {

    @Autowired
    private Environment environment;

    @RateLimit(value = 2, time = 5) // 每5秒最多允许2次调用
    @RequestMapping("/hello")
    public String hello() {
        String port = environment.getProperty("local.server.port");
        System.out.println("hello-world " + port);
        return "hello-world " + port;
    }
    @RequestMapping("/hello/123")
    public String hello123() {
        String port = environment.getProperty("local.server.port");
        System.out.println("hello-world123 " + port);
        return "hello-world " + port;
    }
    @RequestMapping("/lohhe")
    public String hello123123(@RequestParam String name) {
        String port = environment.getProperty("local.server.port");
        System.out.println("lohhe-world123 " + port+", name = " + name);
        return "hello-world " + port+", name = " + name;
    }
}

