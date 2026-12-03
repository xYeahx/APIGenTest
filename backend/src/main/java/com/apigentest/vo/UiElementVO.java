package com.apigentest.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UiElementVO {

    private Long id;

    private Long projectId;

    private String name;

    private String pageUrl;

    private String locatorType;

    private String locatorValue;

    private String description;

    private Integer status;

    private Long creatorId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** 被步骤引用次数，用于评估删除影响 */
    private Long refCount;
}
