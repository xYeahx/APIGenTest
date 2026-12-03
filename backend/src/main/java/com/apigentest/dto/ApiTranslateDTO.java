package com.apigentest.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * AI 生成中文接口名称的请求：一次一批（前端分批调用，避免单次请求超时）
 */
@Data
public class ApiTranslateDTO {

    @NotEmpty(message = "id 列表不能为空")
    private List<Long> ids;
}
