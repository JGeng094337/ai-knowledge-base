package org.example.aiknowledgebase.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
//使MyBatis-Plus的selectPage()方法能自动生成正确的分页SQL（如LIMIT ? OFFSET ?）
public class MyBatisPlusConfig {
    @Bean       //通过Bean将MybatisPlusInterceptor注册成Spring容器
    public MybatisPlusInterceptor mybatisPlusInterceptor(){
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        //添加分页插件，指定数据库类型为MySQL      MySQL数据库的分页拦截器（PaginationInnerInterceptor）
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}
