package com.apigentest.service.ui;

import lombok.Getter;

import java.util.Map;

/**
 * UI 运行配置（对应 ui_scenario.config JSON）。
 * 场景保存时已合并默认值，这里再做一次兜底，避免直接改库导致缺失配置项
 */
@Getter
public class UiRunConfig {

    private final String browser;
    private final boolean headless;
    private final int windowWidth;
    private final int windowHeight;
    private final long stepTimeoutMs;
    private final long waitBeforeMs;
    private final long waitAfterMs;
    private final boolean screenshotOnFail;
    private final boolean screenshotOnEveryStep;
    private final boolean ignoreCertError;

    private UiRunConfig(Map<String, Object> config) {
        this.browser = stringValue(config, "browser", "chrome");
        this.headless = boolValue(config, "headless", true);
        this.windowWidth = (int) longValue(config, "windowWidth", 1280);
        this.windowHeight = (int) longValue(config, "windowHeight", 720);
        this.stepTimeoutMs = longValue(config, "stepTimeoutMs", 15000);
        this.waitBeforeMs = longValue(config, "waitBeforeMs", 0);
        this.waitAfterMs = longValue(config, "waitAfterMs", 0);
        this.screenshotOnFail = boolValue(config, "screenshotOnFail", true);
        this.screenshotOnEveryStep = boolValue(config, "screenshotOnEveryStep", false);
        this.ignoreCertError = boolValue(config, "ignoreCertError", true);
    }

    public static UiRunConfig from(Map<String, Object> config) {
        return new UiRunConfig(config == null ? Map.of() : config);
    }

    private static String stringValue(Map<String, Object> config, String key, String fallback) {
        Object value = config.get(key);
        if (value == null) {
            return fallback;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? fallback : text;
    }

    private static boolean boolValue(Map<String, Object> config, String key, boolean fallback) {
        Object value = config.get(key);
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value == null) {
            return fallback;
        }
        return Boolean.parseBoolean(String.valueOf(value).trim());
    }

    private static long longValue(Map<String, Object> config, String key, long fallback) {
        Object value = config.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
