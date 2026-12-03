package com.apigentest.dto;

import lombok.Data;

import java.util.List;

/**
 * UI 执行范围：type = all / scenarioIds
 */
@Data
public class UiScopeDTO {

    private String type;

    private List<Long> scenarioIds;

    /** 由通用执行范围转换：定时任务 / CI 触发 UI 执行时复用同一份范围配置 */
    public static UiScopeDTO from(ScopeDTO scope) {
        UiScopeDTO ui = new UiScopeDTO();
        if (scope != null) {
            ui.setType(scope.getType());
            ui.setScenarioIds(scope.getScenarioIds());
        }
        return ui;
    }
}
