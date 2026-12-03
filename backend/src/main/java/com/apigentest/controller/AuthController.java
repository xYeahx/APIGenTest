package com.apigentest.controller;

import com.apigentest.common.Result;
import com.apigentest.dto.LoginDTO;
import com.apigentest.dto.RegisterDTO;
import com.apigentest.service.UserService;
import com.apigentest.vo.LoginVO;
import com.apigentest.vo.UserVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证模块：注册 / 登录 / 当前用户 / 退出
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    public Result<Void> register(@Valid @RequestBody RegisterDTO dto) {
        userService.register(dto);
        return Result.ok();
    }

    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto) {
        return Result.ok(userService.login(dto));
    }

    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.ok(userService.getCurrentUser());
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        // 服务端吊销：token_version +1，旧 token 立即失效（不只是前端清本地存储）
        userService.logout();
        return Result.ok();
    }
}
