package com.apigentest.controller;

import com.apigentest.common.Result;
import com.apigentest.dto.UiRunRequestDTO;
import com.apigentest.service.UiExecutionService;
import com.apigentest.vo.UiStepResultVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * UI 执行接口：单场景执行、批量执行、步骤级明细（含失败截图）
 */
@RestController
@RequestMapping("/api")
public class UiExecutionController {

    private final UiExecutionService uiExecutionService;

    public UiExecutionController(UiExecutionService uiExecutionService) {
        this.uiExecutionService = uiExecutionService;
    }

    /** 执行单个场景 */
    @PostMapping("/ui/scenarios/{id}/run")
    public Result<Map<String, Long>> run(@PathVariable Long id) {
        return Result.ok(Map.of("executionId", uiExecutionService.run(id)));
    }

    /** 批量 / 范围执行（scope：all / scenarioIds） */
    @PostMapping("/ui/executions/run")
    public Result<Map<String, Long>> runBatch(@Valid @RequestBody UiRunRequestDTO dto) {
        return Result.ok(Map.of("executionId", uiExecutionService.runBatch(dto)));
    }

    /** 步骤级明细（含失败信息与截图地址） */
    @GetMapping("/executions/{executionId}/details/{detailId}/steps")
    public Result<List<UiStepResultVO>> steps(@PathVariable Long executionId, @PathVariable Long detailId) {
        return Result.ok(uiExecutionService.stepResults(executionId, detailId));
    }
}
