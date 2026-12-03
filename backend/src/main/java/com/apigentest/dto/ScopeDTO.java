package com.apigentest.dto;

import lombok.Data;

import java.util.List;

/**
 * 执行范围：接口执行 type = caseIds / apiIds / all；UI 执行 type = scenarioIds / all
 */
@Data
public class ScopeDTO {

    private String type;

    private List<Long> caseIds;

    private List<Long> apiIds;

    /** UI 场景执行范围（execType=2 时使用） */
    private List<Long> scenarioIds;
}
