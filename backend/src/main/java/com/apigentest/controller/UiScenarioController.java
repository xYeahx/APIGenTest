package com.apigentest.controller;

import com.apigentest.common.Result;
import com.apigentest.dto.UiScenarioDTO;
import com.apigentest.dto.UiStepsSaveDTO;
import com.apigentest.service.UiScenarioService;
import com.apigentest.vo.UiScenarioVO;
import com.apigentest.vo.UiStepVO;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * UI 场景与步骤接口：项目成员可读，owner / member 可写，只读成员写操作返回 403
 */
@RestController
@RequestMapping("/api")
public class UiScenarioController {

    private final UiScenarioService uiScenarioService;

    public UiScenarioController(UiScenarioService uiScenarioService) {
        this.uiScenarioService = uiScenarioService;
    }

    /** 场景列表（含步骤数与最近一次执行状态） */
    @GetMapping("/projects/{projectId}/ui/scenarios")
    public Result<Page<UiScenarioVO>> list(@PathVariable Long projectId,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(defaultValue = "1") long page,
                                           @RequestParam(defaultValue = "10") long size) {
        return Result.ok(uiScenarioService.list(projectId, keyword, page, size));
    }

    /** 新建场景 */
    @PostMapping("/ui/scenarios")
    public Result<UiScenarioVO> create(@Valid @RequestBody UiScenarioDTO dto) {
        return Result.ok(uiScenarioService.create(dto));
    }

    /** 场景详情（含有序步骤列表） */
    @GetMapping("/ui/scenarios/{id}")
    public Result<UiScenarioVO> detail(@PathVariable Long id) {
        return Result.ok(uiScenarioService.detail(id));
    }

    /** 编辑场景（名称 / 环境 / 前置用例 / config） */
    @PutMapping("/ui/scenarios/{id}")
    public Result<UiScenarioVO> update(@PathVariable Long id, @Valid @RequestBody UiScenarioDTO dto) {
        return Result.ok(uiScenarioService.update(id, dto));
    }

    /** 删除场景（级联清理步骤，保留执行历史） */
    @DeleteMapping("/ui/scenarios/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        uiScenarioService.delete(id);
        return Result.ok();
    }

    /** 步骤全量保存：前端排序后整体提交 */
    @PutMapping("/ui/scenarios/{id}/steps")
    public Result<List<UiStepVO>> saveSteps(@PathVariable Long id, @Valid @RequestBody UiStepsSaveDTO dto) {
        return Result.ok(uiScenarioService.saveSteps(id, dto));
    }
}
