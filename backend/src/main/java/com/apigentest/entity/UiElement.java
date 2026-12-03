package com.apigentest.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * UI 元素库表：项目级集中管理，可被多个场景的步骤复用
 */
@Data
@TableName("ui_element")
public class UiElement {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long projectId;

    /** 元素名称，项目内唯一 */
    private String name;

    /** 所属页面，便于归类，可空 */
    private String pageUrl;

    /** 定位方式：css / xpath / text */
    private String locatorType;

    /** 定位表达式 */
    private String locatorValue;

    private String description;

    /** 1 启用 / 0 禁用 */
    private Integer status;

    private Long creatorId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
