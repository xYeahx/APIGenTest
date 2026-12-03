package com.apigentest.service.ui;

/**
 * 步骤执行失败（元素定位超时 / 断言不通过 / 配置错误），
 * 消息即写入 ui_step_result.error_message，并作为场景失败原因
 */
public class UiStepFailedException extends RuntimeException {

    public UiStepFailedException(String message) {
        super(message);
    }
}
