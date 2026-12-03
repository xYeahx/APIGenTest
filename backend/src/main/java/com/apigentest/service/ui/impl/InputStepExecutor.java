package com.apigentest.service.ui.impl;

import com.apigentest.entity.UiElement;
import com.apigentest.service.ui.UiMessages;
import com.apigentest.service.ui.UiStepContext;
import com.apigentest.service.ui.UiStepExecutor;
import com.apigentest.service.ui.UiStepFailedException;
import org.openqa.selenium.WebElement;
import org.springframework.stereotype.Component;

/**
 * 输入：params = {"value": "admin", "clear": true}
 */
@Component
public class InputStepExecutor implements UiStepExecutor {

    @Override
    public String type() {
        return "input";
    }

    @Override
    public void execute(UiStepContext context) {
        UiElement element = context.stepElement();
        if (element == null) {
            throw new UiStepFailedException("输入步骤未关联有效元素（元素可能已被删除），请重新选择元素");
        }
        String value = context.paramText("value", "");
        boolean clear = context.paramBool("clear", true);
        WebElement target = context.session().find(element, context.session().stepTimeoutMs(), false);
        try {
            if (clear) {
                target.clear();
            }
            target.sendKeys(value);
        } catch (Exception e) {
            throw new UiStepFailedException("输入失败：" + element.getName() + "，原因：" + UiMessages.rootMessage(e));
        }
    }
}
