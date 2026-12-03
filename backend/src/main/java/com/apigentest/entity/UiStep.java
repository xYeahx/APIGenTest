package com.apigentest.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * UI 场景步骤表：params / asserts 均为 JSON 字符串
 */
@Data
@TableName("ui_step")
public class UiStep {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long scenarioId;

    /** 步骤序号，场景内从 1 递增 */
    private Integer seq;

    /** 步骤名称，留空按类型自动生成 */
    private String name;

    /** navigate / input / click / wait / assert */
    private String stepType;

    /** 关联元素库，页面级步骤可空 */
    private Long elementId;

    /** 步骤参数（JSON） */
    private String params;

    /** 断言数组（JSON），可挂在任意步骤；assert 步骤必填 */
    private String asserts;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
