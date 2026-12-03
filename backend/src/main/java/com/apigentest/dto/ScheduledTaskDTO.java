package com.apigentest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 定时任务创建/编辑入参
 */
@Data
public class ScheduledTaskDTO {

    @NotBlank(message = "任务名不能为空")
    private String name;

    /** 支持 5 段或 6 段 cron */
    @NotBlank(message = "cron 表达式不能为空")
    private String cron;

    /** 接口任务必填；UI 任务可空（UI 场景自带绑定环境） */
    private Long environmentId;

    /** 1 接口 / 2 UI，缺省为 1 */
    private Integer execType;

    @NotNull(message = "执行范围不能为空")
    private ScopeDTO scope;

    /** 1 启用 / 0 停用，默认启用 */
    private Integer enabled;
}
