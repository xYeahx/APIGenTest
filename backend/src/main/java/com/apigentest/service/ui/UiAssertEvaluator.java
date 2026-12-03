package com.apigentest.service.ui;

import com.apigentest.dto.UiAssertDTO;
import com.apigentest.entity.UiElement;
import org.openqa.selenium.WebElement;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 断言求值：6 种断言语义，失败信息统一带期望值与实际值（便于失败定位）
 */
@Component
public class UiAssertEvaluator {

    /** 元素类断言的短探针时长：兼顾 SPA 渲染时延与失败时的反馈速度 */
    private static final long EXISTS_PROBE_MS = 3000L;

    /** 执行步骤挂载的全部断言，返回失败描述（空表示全部通过） */
    public List<String> evaluate(List<UiAssertDTO> asserts, UiStepContext context) {
        List<String> errors = new ArrayList<>();
        for (UiAssertDTO assertItem : asserts) {
            String error = evaluateOne(assertItem, context);
            if (error != null) {
                errors.add(error);
            }
        }
        return errors;
    }

    private String evaluateOne(UiAssertDTO assertItem, UiStepContext context) {
        String type = assertItem.getType() == null ? "" : assertItem.getType().trim();
        return switch (type) {
            case "element_exists" -> assertElementExists(assertItem, context);
            case "text_exists" -> assertTextExists(assertItem, context);
            case "element_text" -> assertElementValue(assertItem, context, false);
            case "element_attr" -> assertElementValue(assertItem, context, true);
            case "page_url" -> compare("页面地址", context.session().currentUrl(), assertItem);
            case "page_title" -> compare("页面标题", context.session().pageTitle(), assertItem);
            default -> "不支持的断言类型：" + type;
        };
    }

    private String assertElementExists(UiAssertDTO assertItem, UiStepContext context) {
        UiElement element = context.assertElement(assertItem);
        if (element == null) {
            return "元素存在断言失败：未指定断言元素";
        }
        long timeoutMs = Math.min(context.session().stepTimeoutMs(), EXISTS_PROBE_MS);
        if (context.session().exists(element, timeoutMs)) {
            return null;
        }
        return "元素存在断言失败：未找到元素「" + element.getName() + "」（" + UiLocators.describe(element)
                + "），当前页面：" + context.session().currentUrl();
    }

    private String assertTextExists(UiAssertDTO assertItem, UiStepContext context) {
        String expected = assertItem.getExpected();
        if (expected == null || expected.isBlank()) {
            return "文本存在断言失败：期望值不能为空";
        }
        if (context.session().bodyText().contains(expected)) {
            return null;
        }
        return "文本存在断言失败：页面未包含「" + expected + "」，当前页面：" + context.session().currentUrl();
    }

    private String assertElementValue(UiAssertDTO assertItem, UiStepContext context, boolean attribute) {
        String label = attribute ? "元素属性" : "元素文本";
        UiElement element = context.assertElement(assertItem);
        if (element == null) {
            return label + "断言失败：未指定断言元素";
        }
        WebElement target = context.session().findQuietly(element);
        if (target == null) {
            return label + "断言失败：未找到元素「" + element.getName() + "」（" + UiLocators.describe(element) + "）";
        }
        String actual;
        if (attribute) {
            String attr = assertItem.getAttr();
            if (attr == null || attr.isBlank()) {
                return "元素属性断言失败：未指定属性名";
            }
            actual = target.getAttribute(attr);
        } else {
            actual = target.getText();
        }
        String error = compare(label, actual, assertItem);
        return error == null ? null : error + "（元素：" + element.getName() + "）";
    }

    private String compare(String label, String actual, UiAssertDTO assertItem) {
        String expected = assertItem.getExpected() == null ? "" : assertItem.getExpected();
        String actualText = actual == null ? "" : actual;
        String op = assertItem.getOp() == null || assertItem.getOp().isBlank()
                ? "contains" : assertItem.getOp().trim();
        boolean passed = switch (op) {
            case "eq" -> actualText.equals(expected);
            case "not_contains" -> !actualText.contains(expected);
            default -> actualText.contains(expected);
        };
        if (passed) {
            return null;
        }
        String opName = switch (op) {
            case "eq" -> "等于";
            case "not_contains" -> "不包含";
            default -> "包含";
        };
        return label + "断言失败：期望" + opName + "「" + expected + "」，实际「" + actualText + "」";
    }
}
