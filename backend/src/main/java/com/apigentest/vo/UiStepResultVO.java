package com.apigentest.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UiStepResultVO {

    private Long id;

    private Long detailId;

    private Long executionId;

    private Long stepId;

    private Integer seq;

    private String stepName;

    private String stepType;

    /** 1 通过 / 2 失败 / 3 异常 */
    private Integer status;

    private String errorMessage;

    /** 截图访问路径（/uploads/ui-screenshot/...），由 /uploads/** 静态映射直接访问 */
    private String screenshotPath;

    private String pageUrl;

    private Long durationMs;

    private LocalDateTime createdAt;
}
