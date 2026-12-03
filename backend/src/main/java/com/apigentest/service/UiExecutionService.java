package com.apigentest.service;

import com.apigentest.dto.UiRunRequestDTO;
import com.apigentest.dto.UiScopeDTO;
import com.apigentest.vo.UiStepResultVO;

import java.util.List;
import java.util.function.Consumer;

public interface UiExecutionService {

    /** 执行单个 UI 场景，返回 executionId（异步执行，浏览器串行） */
    Long run(Long scenarioId);

    /** 批量 / 范围执行（scope：all / scenarioIds），返回 executionId */
    Long runBatch(UiRunRequestDTO dto);

    /** 系统级触发（定时任务 / CI）：跳过用户上下文校验，指定 triggerType 与操作人，完成后回调 */
    Long runBySystem(Long projectId, Long operatorId, UiScopeDTO scope, int triggerType, Consumer<Long> onFinished);

    /** 场景级步骤明细（含失败信息与截图地址） */
    List<UiStepResultVO> stepResults(Long executionId, Long detailId);
}
