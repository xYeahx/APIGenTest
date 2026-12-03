package com.apigentest.service.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

/**
 * 用例生成 Prompt 构建：注入接口定义 + 业务描述，约束严格 JSON 输出
 */
@Component
public class LlmPromptBuilder {

    private static final int SPEC_MAX_LENGTH = 8000;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /** Prompt 版本号（P2-2 埋点，修改 Prompt 时递增） */
    public static final String PROMPT_VERSION = "v2";

    public static final String SYSTEM_PROMPT = """
            你是接口自动化测试专家。根据给定的 OpenAPI 接口定义，为接口生成可执行的接口测试用例。
            要求：
            1. 覆盖正常（normal）、边界（boundary，如空值/超长/非法类型）、异常（exception，如错误参数/错误 Token）三类场景，每类至少 1 条；
            2. urlTemplate 必须严格等于 {{baseUrl}} 拼接用户消息中给出的「接口路径」，禁止添加任何额外前缀（如 servers 里的 /api/v3）；引用变量使用 {{env:变量名}} 语法；
            3. asserts 支持 type=statusCode（expect 为数字状态码）、type=field（path 为 JSONPath，condition 支持 notEmpty/equal）;
            4. extractVars 用于从响应提取变量（from=response，expr 为 JSONPath，varName 为变量名），登录类接口必须提取 token;
            5. 必须只输出一个 JSON 对象，禁止输出 markdown 代码块、注释或任何解释文字。
            输出格式（严格）：
            {"results":[{"apiId":<接口ID数字>,"cases":[{"name":"用例名","scenarioType":"normal|boundary|exception","method":"POST","urlTemplate":"{{baseUrl}}/接口路径","headers":{...},"queryParams":{...},"body":{...},"asserts":[{"type":"statusCode","expect":200}],"extractVars":[{"from":"response","expr":"$.data.token","varName":"token"}]}]}]}
            """;

    public String buildUserContent(Long apiId, String apiPath, String apiSummary, String businessDesc, String specJson) {
        StringBuilder sb = new StringBuilder();
        sb.append("接口 ID：").append(apiId).append("\n");
        String path = apiPath == null ? "" : apiPath;
        sb.append("接口路径：").append(path).append("（urlTemplate 只能是 {{baseUrl}}").append(path).append("）\n");
        sb.append("接口名称：").append(apiSummary == null ? "" : apiSummary).append("\n");
        if (businessDesc != null && !businessDesc.isBlank()) {
            sb.append("业务背景：").append(businessDesc).append("\n");
        }
        sb.append("接口 OpenAPI 定义（JSON）：\n");
        sb.append(truncate(stripServers(specJson)));
        return sb.toString();
    }

    /** 剔除 servers：它的 basePath 由环境 baseUrl 承担，保留会让模型重复拼接前缀 */
    private String stripServers(String specJson) {
        if (specJson == null || specJson.isBlank()) {
            return "";
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(specJson);
            if (node instanceof ObjectNode) {
                ((ObjectNode) node).remove("servers");
                return node.toString();
            }
        } catch (Exception e) {
            // 非 JSON 定义时按原文返回
        }
        return specJson;
    }

    private String truncate(String spec) {
        if (spec == null) {
            return "";
        }
        return spec.length() <= SPEC_MAX_LENGTH ? spec : spec.substring(0, SPEC_MAX_LENGTH) + "\n...（定义过长已截断）";
    }
}
