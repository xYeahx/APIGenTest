package com.apigentest.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class UiAssertDTO {

    /** element_exists / text_exists / element_text / element_attr / page_url / page_title */
    @NotBlank(message = "断言类型不能为空")
    private String type;

    /** 断言目标元素，缺省时使用步骤的 elementId */
    private Long elementId;

    /** element_attr 断言对应的属性名 */
    private String attr;

    /** eq / contains / not_contains，默认 contains */
    private String op;

    /** 期望值，支持 {{变量名}} */
    private String expected;
}
