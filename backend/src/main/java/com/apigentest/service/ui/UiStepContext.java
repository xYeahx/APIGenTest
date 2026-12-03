package com.apigentest.service.ui;

import com.apigentest.common.VariableResolver;
import com.apigentest.dto.UiAssertDTO;
import com.apigentest.entity.UiElement;
import com.apigentest.entity.UiStep;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.openqa.selenium.WebDriver;

import java.util.List;
import java.util.Map;

/**
 * 单步执行上下文：步骤参数 / 断言的变量替换、元素解析、浏览器会话访问
 */
public class UiStepContext {

    private final UiBrowserSession session;
    private final UiStep step;
    private final Map<String, String> vars;
    private final Map<Long, UiElement> elements;
    private final VariableResolver variableResolver;
    private final ObjectMapper objectMapper;

    private JsonNode paramsCache;
    private List<UiAssertDTO> assertsCache;

    public UiStepContext(UiBrowserSession session, UiStep step, Map<String, String> vars,
                        Map<Long, UiElement> elements, VariableResolver variableResolver,
                        ObjectMapper objectMapper) {
        this.session = session;
        this.step = step;
        this.vars = vars;
        this.elements = elements;
        this.variableResolver = variableResolver;
        this.objectMapper = objectMapper;
    }

    public UiBrowserSession session() {
        return session;
    }

    public WebDriver driver() {
        return session.driver();
    }

    public UiStep step() {
        return step;
    }

    /** 步骤参数（已完成 {{变量名}} 替换） */
    public JsonNode params() {
        if (paramsCache == null) {
            String json = step.getParams();
            if (json == null || json.isBlank()) {
                paramsCache = objectMapper.createObjectNode();
            } else {
                String substituted = variableResolver.substituteJsonString(json, Map.of(), vars);
                try {
                    paramsCache = objectMapper.readTree(substituted);
                } catch (Exception e) {
                    throw new UiStepFailedException("步骤参数不是合法 JSON：" + substituted);
                }
            }
        }
        return paramsCache;
    }

    public String paramText(String key, String fallback) {
        JsonNode value = params().get(key);
        if (value == null || value.isNull()) {
            return fallback;
        }
        String text = value.asText(fallback);
        return text == null || text.isBlank() ? fallback : text;
    }

    public long paramLong(String key, long fallback) {
        JsonNode value = params().get(key);
        if (value == null || value.isNull()) {
            return fallback;
        }
        if (value.isNumber()) {
            return value.asLong();
        }
        try {
            return Long.parseLong(value.asText().trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public boolean paramBool(String key, boolean fallback) {
        JsonNode value = params().get(key);
        if (value == null || value.isNull()) {
            return fallback;
        }
        return value.isBoolean() ? value.asBoolean() : Boolean.parseBoolean(value.asText().trim());
    }

    /** 步骤挂载的断言（已完成 {{变量名}} 替换） */
    public List<UiAssertDTO> asserts() {
        if (assertsCache == null) {
            String json = step.getAsserts();
            if (json == null || json.isBlank()) {
                assertsCache = List.of();
            } else {
                try {
                    String substituted = variableResolver.substituteJsonString(json, Map.of(), vars);
                    assertsCache = objectMapper.readValue(substituted, new TypeReference<List<UiAssertDTO>>() { });
                } catch (Exception e) {
                    throw new UiStepFailedException("断言配置不是合法 JSON：" + json);
                }
            }
        }
        return assertsCache;
    }

    public UiElement stepElement() {
        return step.getElementId() == null ? null : elements.get(step.getElementId());
    }

    /** 断言目标元素：断言自身指定优先，缺省回退到步骤元素 */
    public UiElement assertElement(UiAssertDTO assertItem) {
        Long elementId = assertItem.getElementId() != null ? assertItem.getElementId() : step.getElementId();
        return elementId == null ? null : elements.get(elementId);
    }

    /** 相对地址补全环境 baseUrl；无环境时只允许绝对地址 */
    public String resolveUrl(String url) {
        if (url == null || url.isBlank()) {
            throw new UiStepFailedException("打开页面步骤缺少 url 参数");
        }
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return url;
        }
        String base = vars.get("baseUrl");
        if (base == null || base.isBlank()) {
            throw new UiStepFailedException("步骤地址为相对路径，但场景未绑定环境（缺少 baseUrl）：" + url);
        }
        String trimmedBase = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        String suffix = url.startsWith("/") ? url : "/" + url;
        return trimmedBase + suffix;
    }
}
