package com.assessify.config;

import com.assessify.security.AccountSessionInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * MVC tweaks: long lived static assets and simple view controllers.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    /** Seconds browsers may cache CSS/JS. Set to 0 during development so edits appear on reload. */
    private final int staticCacheSeconds;

    private final AccountSessionInterceptor sessions;

    public WebConfig(AccountSessionInterceptor sessions,
                     @Value("${assessify.static-cache-seconds:3600}") int staticCacheSeconds) {
        this.sessions = sessions;
        this.staticCacheSeconds = staticCacheSeconds;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(sessions).addPathPatterns("/dashboard", "/student/**", "/teacher/**");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/css/**", "/js/**", "/img/**")
                .addResourceLocations("classpath:/static/css/", "classpath:/static/js/", "classpath:/static/img/")
                .setCachePeriod(staticCacheSeconds);
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/access-denied").setViewName("error/access-denied");
    }
}
