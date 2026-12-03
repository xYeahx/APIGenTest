package com.apigentest.service.ui;

import com.apigentest.common.BusinessException;
import com.apigentest.common.ErrorCode;
import com.apigentest.entity.UiElement;
import org.openqa.selenium.By;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 元素定位：把元素库的 css / xpath / text 三种定位方式翻译为 Selenium By
 */
public final class UiLocators {

    private UiLocators() {
    }

    /**
     * 定位候选清单：text 定位先按元素自身文本精确匹配，再退化为包含匹配，
     * 页面文案轻微调整时仍能命中
     */
    public static List<By> candidates(UiElement element) {
        String value = element.getLocatorValue() == null ? "" : element.getLocatorValue().trim();
        if (value.isEmpty()) {
            throw new UiStepFailedException("元素「" + element.getName() + "」未配置定位表达式");
        }
        String type = element.getLocatorType() == null ? "css"
                : element.getLocatorType().trim().toLowerCase(Locale.ROOT);
        List<By> candidates = new ArrayList<>(2);
        switch (type) {
            case "css" -> candidates.add(By.cssSelector(value));
            case "xpath" -> candidates.add(By.xpath(value));
            case "text" -> {
                candidates.add(By.xpath("//*[normalize-space(text())=" + xpathLiteral(value) + "]"));
                candidates.add(By.xpath("//*[contains(normalize-space(text())," + xpathLiteral(value) + "]"));
            }
            default -> throw new BusinessException(ErrorCode.PARAM_INVALID,
                    "元素「" + element.getName() + "」定位方式不支持：" + type);
        }
        return candidates;
    }

    /** 定位描述，用于失败信息与报告展示 */
    public static String describe(UiElement element) {
        return element.getLocatorType() + "=" + element.getLocatorValue();
    }

    /** XPath 字符串字面量：值同时含单双引号时用 concat 拼接，避免拼接出的表达式不合法 */
    public static String xpathLiteral(String value) {
        if (!value.contains("'")) {
            return "'" + value + "'";
        }
        if (!value.contains("\"")) {
            return "\"" + value + "\"";
        }
        String[] parts = value.split("'", -1);
        StringBuilder sb = new StringBuilder("concat(");
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append(", \"'\", ");
            }
            sb.append("'").append(parts[i]).append("'");
        }
        return sb.append(")").toString();
    }
}
