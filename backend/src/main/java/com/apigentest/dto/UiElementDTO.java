package com.apigentest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UiElementDTO {

    /** 新建必填 */
    private Long projectId;

    @NotBlank(message = "元素名称不能为空")
    @Size(max = 100, message = "元素名称最长 100 个字符")
    private String name;

    @Size(max = 500, message = "所属页面最长 500 个字符")
    private String pageUrl;

    @NotBlank(message = "定位方式不能为空")
    @Pattern(regexp = "css|xpath|text", message = "定位方式仅支持 css / xpath / text")
    private String locatorType;

    @NotBlank(message = "定位表达式不能为空")
    @Size(max = 500, message = "定位表达式最长 500 个字符")
    private String locatorValue;

    @Size(max = 255, message = "说明最长 255 个字符")
    private String description;

    /** 1 启用 / 0 禁用，缺省为 1 */
    private Integer status;
}
