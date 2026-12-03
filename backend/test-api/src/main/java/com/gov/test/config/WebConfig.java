package com.gov.test.config;

import com.gov.test.security.JwtInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;

    public WebConfig(JwtInterceptor jwtInterceptor) {
        this.jwtInterceptor = jwtInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/ec/shop/me", "/ec/shop/interests", "/ec/shop/recommended-products",
                        "/ec/shop/cart", "/ec/shop/cart/**", "/ec/shop/checkout",
                        "/ec/shop/orders/**", "/ec/flash-sale/orders", "/ec/mcp/assistant", "/ec/mcp/assistant/history", "/ec/support/ticket");
    }
}
