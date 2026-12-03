package com.apigentest.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
public class UiScenarioVO {

    private Long id;

    private Long projectId;

    private Long environmentId;

    /** 环境名（列表展示用） */
    private String environmentName;

    private String name;

    private String description;

    /** 前置接口用例ID列表 */
    private List<Long> preCaseIds;

    /** 运行配置 */
    private Map<String, Object> config;

    private Integer status;

    private Long creatorId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private Integer stepCount;

    /** 最近一次执行状态：1 通过 / 2 失败 / 3 异常，未执行过为空 */
    private Integer lastStatus;

    private LocalDateTime lastRunAt;

    /** 步骤列表：仅场景详情返回，列表接口为 null */
    private List<UiStepVO> steps;
}
