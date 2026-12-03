package com.apigentest.controller;

import com.apigentest.common.Result;
import com.apigentest.service.CaptchaService;
import com.apigentest.vo.CaptchaVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录验证码（免登录）：GET /api/captcha
 */
@RestController
@RequestMapping("/api/captcha")
public class CaptchaController {

    private final CaptchaService captchaService;

    public CaptchaController(CaptchaService captchaService) {
        this.captchaService = captchaService;
    }

    @GetMapping
    public Result<CaptchaVO> captcha() {
        return Result.ok(captchaService.generate());
    }
}
