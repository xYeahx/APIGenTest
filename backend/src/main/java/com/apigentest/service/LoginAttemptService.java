package com.apigentest.service;

/**
 * 登录失败计数（Redis）：连续失败达到阈值后，登录必须携带图形验证码
 */
public interface LoginAttemptService {

    /** 当前连续失败次数 */
    int getFailures(String username);

    /** 记录一次失败（带过期窗口） */
    void recordFailure(String username);

    /** 登录成功后清空计数 */
    void clear(String username);
}
