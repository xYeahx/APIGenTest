package com.apigentest.service.ui.impl;

import com.apigentest.service.ui.UiStepContext;
import com.apigentest.service.ui.UiStepExecutor;
import com.apigentest.service.ui.UiStepFailedException;
import org.springframework.stereotype.Component;

/**
 * 断言步骤：本身不产生浏览器动作，断言统一由 UiAssertEvaluator 在步骤动作之后执行，
 * 这里只校验断言配置非空
 */
@Component
public class AssertStepExecutor implements UiStepExecutor {

    @Override
    public String type() {
        return "assert";
    }

    @Override
    public void execute(UiStepContext context) {
        if (context.asserts().isEmpty()) {
            throw new UiStepFailedException("断言步骤未配置断言");
        }
    }
}
