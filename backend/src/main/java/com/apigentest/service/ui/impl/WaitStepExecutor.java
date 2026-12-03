package com.apigentest.service.ui.impl;

import com.apigentest.entity.UiElement;
import com.apigentest.service.ui.UiStepContext;
import com.apigentest.service.ui.UiStepExecutor;
import com.apigentest.service.ui.UiStepFailedException;
import org.springframework.stereotype.Component;

/**
 * 等待：{"mode": "time", "ms": 2000} 或 {"mode": "element", "timeoutMs": 10000}
 */
@Component
public class WaitStepExecutor implements UiStepExecutor {

    @Override
    public String type() {
        return "wait";
    }

    @Override
    public void execute(UiStepContext context) {
        String mode = context.paramText("mode", "time");
        if ("element".equalsIgnoreCase(mode)) {
            UiElement element = context.stepElement();
            if (element == null) {
                throw new UiStepFailedException("等待步骤按元素等待，但未关联有效元素");
            }
            long timeoutMs = context.paramLong("timeoutMs", context.session().stepTimeoutMs());
            context.session().find(element, timeoutMs, false);
            return;
        }
        context.session().sleep(context.paramLong("ms", 1000L));
    }
}
