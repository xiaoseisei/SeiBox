package com.seibox.seibox.common;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置。
 *
 * 职责：
 * 1. 为开发者门户 SPA 提供 fallback 路由——直接访问 /developer/release-studio 等路径时
 *    不返回 404，而是转发到 index.html 让 React Router 接管。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        // SPA fallback：所有 /developer/ 下的无后缀路径 → index.html
        registry.addViewController("/developer/")
                .setViewName("forward:/developer/index.html");
        registry.addViewController("/developer/{path:[^\\.]*}")
                .setViewName("forward:/developer/index.html");
        registry.addViewController("/developer/{path:[^\\.]*}/{subpath:[^\\.]*}")
                .setViewName("forward:/developer/index.html");
    }
}
