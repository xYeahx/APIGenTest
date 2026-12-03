package com.apigentest.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class UiStepDTO {

    @NotNull(message = "步骤序号不能为空")
    @Min(value = 1, message = "步骤序号从 1 开始")
    private Integer seq;

    @Size(max = 100, message = "步骤名称最长 100 个字符")
    private String name;

    @NotBlank(message = "步骤类型不能为空")
    @Pattern(regexp = "navigate|input|click|wait|assert",
            message = "步骤类型仅支持 navigate / input / click / wait / assert")
    private String stepType;

    /** 关联元素库；navigate / wait / assert 可空 */
    private Long elementId;

    /** 步骤参数，结构随 stepType 不同（见设计文档 4.3） */
    private Map<String, Object> params;

    /** 断言数组，可挂在任意步骤；assert 步骤必填 */
    private List<UiAssertDTO> asserts;
}
