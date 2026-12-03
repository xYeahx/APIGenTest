package com.apigentest.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 登录图形验证码配置（application.yml 中 app.captcha.*）
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.captcha")
public class CaptchaProperties {

    /** 验证码有效期（秒），过期后需刷新 */
    private int ttlSeconds = 180;

    /**
     * true：每次登录都强制校验验证码；
     * false：同一用户名连续失败达到 failThreshold 后才强制要求（兼容 CI / 回归脚本）
     */
    private boolean requireAlways = false;

    /** 触发强制验证码所需的连续失败次数 */
    private int failThreshold = 3;

    /** 登录失败计数窗口（秒） */
    private int failWindowSeconds = 900;
}
