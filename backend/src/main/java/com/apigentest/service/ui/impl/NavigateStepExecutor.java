package com.apigentest.service.ui.impl;

import com.apigentest.service.ui.UiMessages;
import com.apigentest.service.ui.UiStepContext;
import com.apigentest.service.ui.UiStepExecutor;
import com.apigentest.service.ui.UiStepFailedException;
import org.springframework.stereotype.Component;

/**
 * 打开页面：params = {"url": "{{baseUrl}}/login"}
 */
@Component
public class NavigateStepExecutor implements UiStepExecutor {

    @Override
    public String type() {
        return "navigate";
    }

    @Override
    public void execute(UiStepContext context) {
        String url = context.resolveUrl(context.paramText("url", null));
        try {
            context.driver().get(url);
        } catch (UiStepFailedException e) {
            throw e;
        } catch (Exception e) {
            throw new UiStepFailedException("打开页面失败：" + url + "，原因：" + UiMessages.rootMessage(e));
        }
    }
}
