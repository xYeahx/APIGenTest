package com.apigentest.service;

import com.apigentest.vo.CaptchaVO;

/**
 * 登录图形验证码：生成 4 位字符图片，答案存 Redis（TTL + 一次性消费），
 * 用于防止脚本暴力破解登录。
 */
public interface CaptchaService {

    /** 生成新验证码，返回标识与图片 */
    CaptchaVO generate();

    /** 校验并立即消费验证码（无论对错都失效，防止同一验证码重放） */
    boolean verifyAndConsume(String captchaId, String captchaCode);
}
