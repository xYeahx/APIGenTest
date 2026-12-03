package com.apigentest.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.jayway.jsonpath.JsonPath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 变量上下文工具：{{变量名}} / {{env:变量名}} 占位符替换、JSON 递归替换与响应变量提取。
 * 接口执行引擎与 UI 执行引擎共用同一份实现，保证两侧变量语义一致。
 */
@Component
public class VariableResolver {

    private static final Logger log = LoggerFactory.getLogger(VariableResolver.class);
    private static final Pattern VAR_PATTERN = Pattern.compile("\\{\\{([^{}]+)}}");

    private final ObjectMapper objectMapper;

    public VariableResolver(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** 替换 {{xxx}} 与 {{env:xxx}} 占位符；未解析到的占位符原样保留 */
    public String substitute(String text, Map<String, String> envVars, Map<String, String> vars) {
        if (text == null || text.isBlank()) {
            return text;
        }
        Matcher matcher = VAR_PATTERN.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String expr = matcher.group(1).trim();
            String value = expr.startsWith("env:") ? envVars.get(expr.substring(4)) : vars.get(expr);
            if (value != null) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
            } else {
                matcher.appendReplacement(sb, matcher.group(0));
            }
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /** 单变量表替换：环境变量与前置接口提取变量已合并到同一上下文时使用（UI 场景） */
    public String substitute(String text, Map<String, String> vars) {
        return substitute(text, Map.of(), vars);
    }

    public Map<String, String> parseStringMap(String json, Map<String, String> envVars, Map<String, String> vars) {
        Map<String, String> map = new HashMap<>();
        JsonNode node = parseJson(json);
        if (node == null || !node.isObject()) {
            return map;
        }
        node.fields().forEachRemaining(e -> {
            String value = e.getValue().isValueNode() ? e.getValue().asText() : e.getValue().toString();
            map.put(e.getKey(), substitute(value, envVars, vars));
        });
        return map;
    }

    public String substituteJsonString(String json, Map<String, String> envVars, Map<String, String> vars) {
        JsonNode node = parseJson(json);
        if (node == null) {
            return substitute(json, envVars, vars);
        }
        return substituteJson(node, envVars, vars).toString();
    }

    public JsonNode substituteJson(JsonNode node, Map<String, String> envVars, Map<String, String> vars) {
        if (node.isTextual()) {
            return TextNode.valueOf(substitute(node.asText(), envVars, vars));
        }
        if (node.isArray()) {
            ArrayNode arr = objectMapper.createArrayNode();
            node.forEach(item -> arr.add(substituteJson(item, envVars, vars)));
            return arr;
        }
        if (node.isObject()) {
            ObjectNode obj = objectMapper.createObjectNode();
            node.fields().forEachRemaining(e -> obj.set(e.getKey(), substituteJson(e.getValue(), envVars, vars)));
            return obj;
        }
        return node;
    }

    /** 环境变量 JSON 解析：只取值节点，键值对平铺到目标 Map */
    public void parseEnvVars(String variablesJson, Map<String, String> target) {
        JsonNode node = parseJson(variablesJson);
        if (node == null || !node.isObject()) {
            return;
        }
        node.fields().forEachRemaining(e -> {
            if (e.getValue().isValueNode()) {
                target.put(e.getKey(), e.getValue().asText());
            }
        });
    }

    public JsonNode parseJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    /** JSONPath 取值；取不到返回 null（不抛异常，交由调用方判定） */
    public String readJsonPath(String body, String path) {
        if (body == null || body.isBlank() || path == null || path.isBlank()) {
            return null;
        }
        try {
            Object value = JsonPath.read(body, path);
            return value == null ? null : String.valueOf(value);
        } catch (Exception e) {
            return null;
        }
    }

    /** 按 {from, expr, varName} 数组从响应体/响应头提取变量，失败项跳过 */
    public void extractVars(String extractVarsJson, Map<String, String> headers,
                            String responseBody, Map<String, String> vars) {
        JsonNode arr = parseJson(extractVarsJson);
        if (arr == null || !arr.isArray()) {
            return;
        }
        for (JsonNode node : arr) {
            String from = node.path("from").asText("response");
            String expr = node.path("expr").asText();
            String varName = node.path("varName").asText();
            if (varName.isBlank() || expr.isBlank()) {
                continue;
            }
            try {
                String value;
                if ("header".equals(from)) {
                    value = headers.get(expr);
                } else {
                    value = readJsonPath(responseBody, expr);
                }
                if (value != null) {
                    vars.put(varName, value);
                }
            } catch (Exception e) {
                log.debug("提取变量失败，已忽略 varName={}", varName);
            }
        }
    }
}
