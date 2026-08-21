package org.example.aiknowledgebase.config;

import org.example.aiknowledgebase.interceptor.JwtInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {
    @Autowired
    private JwtInterceptor jwtInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry){      //InterceptorRegistry:注册和管理拦截器的注册表
        registry.addInterceptor(jwtInterceptor)     //注册对象方法
                .addPathPatterns("/api/**")     //添加包含的路径（拦截）
                .excludePathPatterns(       //添加排除路径
                        "/api/auth/login",
                        "/api/auth/register",
                        // 放行 AI 健康检查接口，方便不登录也能确认 Java -> Python 链路是否连通。
                        // 注意：/api/ai/chat 没有放行，仍然需要 JWT，避免聊天接口被匿名调用。
                        "/api/ai/health",
                        "/doc.html",        //Knife4j文档页面
                        "/v3/api-docs/**",      //OpenAPI的JSON数据接口
                        "/swagger-ui/**",       //Swagger静态资源
                        "/webjars/**"       //Knife4j静态资源
                );
    }
}

