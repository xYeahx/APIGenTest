package com.apigentest.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * UI 步骤执行结果表：seq / step_name / step_type 为快照，步骤删除后历史仍可读
 */
@Data
@TableName("ui_step_result")
public class UiStepResult {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属执行明细（一场景一条） */
    private Long detailId;

    /** 所属执行（冗余，便于按执行查询） */
    private Long executionId;

    /** 步骤，步骤删除后置空 */
    private Long stepId;

    /** 步骤序号（快照） */
    private Integer seq;

    private String stepName;

    private String stepType;

    /** 1 通过 / 2 失败 / 3 异常 */
    private Integer status;

    /** 失败信息，含断言期望值与实际值 */
    private String errorMessage;

    /** 截图相对路径，如 /uploads/ui-screenshot/202609/3/step-4.png */
    private String screenshotPath;

    /** 执行到该步骤时的页面地址 */
    private String pageUrl;

    private Long durationMs;

    private LocalDateTime createdAt;
}
