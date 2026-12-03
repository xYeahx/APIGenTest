package com.apigentest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class UiScenarioDTO {

    /** 新建必填 */
    private Long projectId;

    /** 绑定环境，提供被测站点 baseUrl 与变量 */
    private Long environmentId;

    @NotBlank(message = "场景名不能为空")
    @Size(max = 100, message = "场景名最长 100 个字符")
    private String name;

    @Size(max = 500, message = "场景说明最长 500 个字符")
    private String description;

    /** 前置接口用例ID，执行 UI 步骤前串行执行并注入提取变量 */
    private List<Long> preCaseIds;

    /** 运行配置：browser / headless / stepTimeoutMs / screenshotOnFail 等 */
    private Map<String, Object> config;

    /** 1 启用 / 0 禁用，缺省为 1 */
    private Integer status;
}
