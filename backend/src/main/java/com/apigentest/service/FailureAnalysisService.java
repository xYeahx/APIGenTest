package com.apigentest.service;

import com.apigentest.vo.FailureAnalysisVO;

public interface FailureAnalysisService {

    /** 调用 LLM 对失败明细进行归因分析（已存在则覆盖更新） */
    FailureAnalysisVO analyze(Long detailId);

    /** 查询某条明细的归因结果（未分析过返回 null） */
    FailureAnalysisVO getByDetailId(Long detailId);

    /** 确认归因结果；category 为空表示确认 LLM 原分类，否则记录人工修正后的分类 */
    FailureAnalysisVO confirm(Long id, String category);

    /**
     * 依据归因结论对失败用例发起新一轮执行（测试闭环）：
     * 由失败明细反查所属项目与用例，复用执行引擎按 caseIds 范围触发执行，返回新 executionId。
     *
     * @param detailId      失败执行明细 id
     * @param environmentId 重新执行所使用的环境 id（修复后可能切换环境验证）
     */
    Long rerun(Long detailId, Long environmentId);
}