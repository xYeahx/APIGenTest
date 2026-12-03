package com.apigentest.service;

import com.apigentest.dto.DebugRunDTO;
import com.apigentest.dto.RunRequestDTO;
import com.apigentest.vo.ExecutionDetailVO;
import com.apigentest.vo.ExecutionSummaryVO;
import com.apigentest.vo.PreCaseResultVO;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.util.function.Consumer;

public interface ExecutionService {

    /** 提交执行任务，返回 executionId（异步执行，手动触发） */
    Long run(RunRequestDTO dto);

    /** 系统级触发（定时任务/CI）：跳过用户上下文校验，指定 triggerType 与操作人，完成后回调 */
    Long runBySystem(RunRequestDTO dto, int triggerType, Long operatorId, Consumer<Long> onFinished);

    /** 单条用例调试重放：同步执行并返回结果（不落执行记录） */
    ExecutionDetailVO debugRun(Long caseId, DebugRunDTO dto);

    /**
     * UI 场景接口前置：同步执行单条接口用例并返回提取到的变量（不落执行记录）。
     * 调用方已校验项目写权限，内部只做用例与环境归属校验。
     */
    PreCaseResultVO runPreCase(Long caseId, Long environmentId);

    /** 执行历史（按项目分页，execType 非空时按执行类型过滤；focusId 非空时直接返回该记录所在的一页） */
    Page<ExecutionSummaryVO> list(Long projectId, long page, long size, Long focusId, Integer execType);

    /** 执行汇总（含进度：passRate / detailCount） */
    ExecutionSummaryVO get(Long id);

    /** 用例明细分页（可按状态筛选） */
    Page<ExecutionDetailVO> details(Long id, long page, long size, Integer status);

    /** 单条明细详情 */
    ExecutionDetailVO detail(Long executionId, Long detailId);
}
