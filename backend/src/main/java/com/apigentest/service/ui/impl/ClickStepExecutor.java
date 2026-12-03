package com.apigentest.service.ui.impl;

import com.apigentest.entity.UiElement;
import com.apigentest.service.ui.UiMessages;
import com.apigentest.service.ui.UiStepContext;
import com.apigentest.service.ui.UiStepExecutor;
import com.apigentest.service.ui.UiStepFailedException;
import org.openqa.selenium.WebElement;
import org.springframework.stereotype.Component;

/**
 * 点击：params = {}
 */
@Component
public class ClickStepExecutor implements UiStepExecutor {

    @Override
    public String type() {
        return "click";
    }

    @Override
    public void execute(UiStepContext context) {
        UiElement element = context.stepElement();
        if (element == null) {
            throw new UiStepFailedException("点击步骤未关联有效元素（元素可能已被删除），请重新选择元素");
        }
        WebElement target = context.session().find(element, context.session().stepTimeoutMs(), true);
        try {
            target.click();
        } catch (Exception e) {
            throw new UiStepFailedException("点击失败：" + element.getName() + "，原因：" + UiMessages.rootMessage(e));
        }
    }
}
