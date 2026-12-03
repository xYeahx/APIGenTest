package com.apigentest.vo;

import lombok.Data;

@Data
public class CaptchaVO {

    /** 验证码标识，登录时与 captchaCode 一起提交 */
    private String captchaId;

    /** PNG 图片 base64，可直接作为 img 标签的 src */
    private String imageBase64;

    /** 有效期（秒） */
    private int expiresIn;
}
