package com.apigentest.service.impl;

import com.apigentest.config.CaptchaProperties;
import com.apigentest.service.LoginAttemptService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;

/**
 * 登录失败计数实现：Redis INCR + 过期窗口，登录成功后清零
 */
@Service
public class LoginAttemptServiceImpl implements LoginAttemptService {

    /** Redis key 前缀：login:fail:{username} */
    private static final String KEY_PREFIX = "login:fail:";

    private final StringRedisTemplate redisTemplate;
    private final CaptchaProperties properties;

    public LoginAttemptServiceImpl(StringRedisTemplate redisTemplate, CaptchaProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    @Override
    public int getFailures(String username) {
        String value = redisTemplate.opsForValue().get(key(username));
        if (value == null) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    public void recordFailure(String username) {
        String key = key(username);
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, Duration.ofSeconds(Math.max(properties.getFailWindowSeconds(), 60)));
        }
    }

    @Override
    public void clear(String username) {
        redisTemplate.delete(key(username));
    }

    private String key(String username) {
        return KEY_PREFIX + (username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
    }
}
