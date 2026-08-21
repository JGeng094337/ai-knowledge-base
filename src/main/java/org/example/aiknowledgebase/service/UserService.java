package org.example.aiknowledgebase.service;

import org.example.aiknowledgebase.entity.User;

public interface UserService {
    /**
     * 注册
     * @param user
     * @return
     */
    User register(User user);

    /**
     * 登录
     * @param username
     * @return
     */
    User authenticate(String username, String rawPassword);
}
