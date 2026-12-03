package com.apigentest.vo;

import lombok.Data;

/**
 * AI 翻译后的接口名称（按 id 返回，供前端就地刷新列表）
 */
@Data
public class ApiNameVO {

    private Long id;

    private String summary;
}
