package com.apigentest.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginDTO {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    /** 图形验证码标识（/api/captcha 返回） */
    private String captchaId;

    /** 图形验证码字符（不区分大小写） */
    private String captchaCode;
}
