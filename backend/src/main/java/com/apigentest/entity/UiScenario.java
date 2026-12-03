package com.apigentest.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * UI 场景表：一个场景 = 一次 UI 执行粒度，下挂有序步骤
 */
@Data
@TableName("ui_scenario")
public class UiScenario {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long projectId;

    /** 绑定环境，提供被测站点 baseUrl 与变量 */
    private Long environmentId;

    private String name;

    private String description;

    /** 前置接口用例ID数组（JSON），执行 UI 步骤前串行执行并注入提取变量 */
    private String preCaseIds;

    /** 运行配置（JSON）：browser / headless / stepTimeoutMs / screenshotOnFail 等 */
    private String config;

    /** 1 启用 / 0 禁用 */
    private Integer status;

    private Long creatorId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
