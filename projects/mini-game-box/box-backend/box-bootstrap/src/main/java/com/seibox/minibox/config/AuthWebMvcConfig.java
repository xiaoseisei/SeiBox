package com.seibox.minibox.config;

import com.seibox.minibox.auth.JwtService;
import com.seibox.minibox.common.CurrentUserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AuthWebMvcConfig implements WebMvcConfigurer {

    private final JwtService jwtService;

    public AuthWebMvcConfig(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
            .allowedOriginPatterns("*")
            .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            .allowedHeaders("*")
            .allowCredentials(false)
            .maxAge(3600);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
                if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
                    return true;
                }
                if (isPublicRequest(request)) {
                    return true;
                }

                String authHeader = request.getHeader("Authorization");
                if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                    return false;
                }

                String token = authHeader.substring(7);
                if (!jwtService.validateToken(token)) {
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                    return false;
                }

                CurrentUserContext.setUserId(jwtService.getUserIdFromToken(token));
                return true;
            }

            @Override
            public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
                CurrentUserContext.clear();
            }
        }).addPathPatterns("/api/**");
    }

    private boolean isPublicRequest(HttpServletRequest request) {
        String method = request.getMethod();
        String path = request.getRequestURI();
        if ("POST".equalsIgnoreCase(method) && "/api/auth/login".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/games/home".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && path.matches("/api/games/\\d+")) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/posts".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && path.matches("/api/posts/\\d+")) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && path.matches("/api/files/games/\\d+/manifest")) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && path.matches("/api/files/games/\\d+/version")) {
            return true;
        }
        return "GET".equalsIgnoreCase(method) && path.matches("/api/files/games/\\d+/assets/.+");
    }
}
