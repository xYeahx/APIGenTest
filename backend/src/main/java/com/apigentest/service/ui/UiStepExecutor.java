package com.apigentest.service.ui;

/**
 * 步骤执行器：把一条 ui_step 翻译为浏览器操作。
 * 每种 step_type 对应一个实现类，由 UiExecutionService 按类型分发
 */
public interface UiStepExecutor {

    /** 支持的步骤类型：navigate / input / click / wait / assert */
    String type();

    /** 执行步骤动作，失败时抛 UiStepFailedException */
    void execute(UiStepContext context);
}
