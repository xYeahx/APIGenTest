package com.apigentest.controller;

import com.apigentest.common.Result;
import com.apigentest.dto.UiElementDTO;
import com.apigentest.service.UiElementService;
import com.apigentest.vo.UiElementVO;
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

/**
 * UI 元素库接口：项目成员可读，owner / member 可写，只读成员写操作返回 403
 */
@RestController
@RequestMapping("/api")
public class UiElementController {

    private final UiElementService uiElementService;

    public UiElementController(UiElementService uiElementService) {
        this.uiElementService = uiElementService;
    }

    /** 元素列表（关键字、分页） */
    @GetMapping("/projects/{projectId}/ui/elements")
    public Result<Page<UiElementVO>> list(@PathVariable Long projectId,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(defaultValue = "1") long page,
                                          @RequestParam(defaultValue = "10") long size) {
        return Result.ok(uiElementService.list(projectId, keyword, page, size));
    }

    /** 新建元素 */
    @PostMapping("/ui/elements")
    public Result<UiElementVO> create(@Valid @RequestBody UiElementDTO dto) {
        return Result.ok(uiElementService.create(dto));
    }

    /** 编辑元素 */
    @PutMapping("/ui/elements/{id}")
    public Result<UiElementVO> update(@PathVariable Long id, @Valid @RequestBody UiElementDTO dto) {
        return Result.ok(uiElementService.update(id, dto));
    }

    /** 删除元素（被步骤引用时返回明确提示） */
    @DeleteMapping("/ui/elements/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        uiElementService.delete(id);
        return Result.ok();
    }
}
