package org.example.aiknowledgebase.controller;

import org.example.aiknowledgebase.common.JwtUtil;
import org.example.aiknowledgebase.common.Result;
import org.example.aiknowledgebase.dto.LoginRequest;
import org.example.aiknowledgebase.dto.LoginResponse;
import org.example.aiknowledgebase.dto.RegisterRequest;
import org.example.aiknowledgebase.dto.UserResponse;
import org.example.aiknowledgebase.entity.User;
import org.example.aiknowledgebase.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    @Autowired
    private UserService userService;
    @Autowired
    private JwtUtil jwtUtil;

    @PostMapping("/register")
    public Result<UserResponse> register(@Valid @RequestBody RegisterRequest request){
        User user = new User();
        user.setUsername(request.username());
        user.setPassword(request.password());
        user.setEmail(request.email());
        return Result.success(UserResponse.from(userService.register(user)));
    }

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request){
        User dbuser = userService.authenticate(request.username(), request.password());
        String token = jwtUtil.generateToken(dbuser.getId().longValue(),dbuser.getUsername());
        return Result.success(LoginResponse.of(token, dbuser));
    }
}
