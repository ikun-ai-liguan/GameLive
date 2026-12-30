package com.gamelive.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 注册认证拦截器（路径均相对于 context-path /api）。
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns("/auth/**", "/error", "/error/**", "/actuator/**",
                        "/ws/**", "/swagger-ui/**", "/v3/api-docs/**", "/live/bili-playurl",
                        "/live/bili-stream", "/discovery/**", "/system/lan-ip");
    }
}
