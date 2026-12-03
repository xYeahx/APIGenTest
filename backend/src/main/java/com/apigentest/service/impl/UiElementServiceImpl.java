package com.apigentest.service.impl;

import com.apigentest.common.BusinessException;
import com.apigentest.common.ErrorCode;
import com.apigentest.common.UserContext;
import com.apigentest.dto.UiElementDTO;
import com.apigentest.entity.UiElement;
import com.apigentest.mapper.UiElementMapper;
import com.apigentest.mapper.UiStepMapper;
import com.apigentest.service.ProjectService;
import com.apigentest.service.UiElementService;
import com.apigentest.vo.UiElementVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class UiElementServiceImpl implements UiElementService {

    private final UiElementMapper uiElementMapper;
    private final UiStepMapper uiStepMapper;
    private final ProjectService projectService;

    public UiElementServiceImpl(UiElementMapper uiElementMapper, UiStepMapper uiStepMapper,
                                ProjectService projectService) {
        this.uiElementMapper = uiElementMapper;
        this.uiStepMapper = uiStepMapper;
        this.projectService = projectService;
    }

    @Override
    public Page<UiElementVO> list(Long projectId, String keyword, long page, long size) {
        projectService.requireRead(projectId);
        LambdaQueryWrapper<UiElement> wrapper = new LambdaQueryWrapper<UiElement>()
                .eq(UiElement::getProjectId, projectId)
                .orderByDesc(UiElement::getId);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(UiElement::getName, kw)
                    .or().like(UiElement::getLocatorValue, kw)
                    .or().like(UiElement::getPageUrl, kw));
        }
        Page<UiElement> entityPage = uiElementMapper.selectPage(new Page<>(Math.max(page, 1), size), wrapper);
        Map<Long, Long> refCounts = refCounts(entityPage.getRecords().stream().map(UiElement::getId).toList());
        Page<UiElementVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        voPage.setRecords(entityPage.getRecords().stream()
                .map(e -> toVO(e, refCounts.getOrDefault(e.getId(), 0L)))
                .toList());
        return voPage;
    }

    @Override
    public UiElementVO create(UiElementDTO dto) {
        if (dto.getProjectId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "projectId 不能为空");
        }
        projectService.requireWrite(dto.getProjectId());
        String name = dto.getName().trim();
        ensureNameUnique(dto.getProjectId(), name, null);
        UiElement entity = new UiElement();
        entity.setProjectId(dto.getProjectId());
        entity.setName(name);
        entity.setPageUrl(dto.getPageUrl());
        entity.setLocatorType(dto.getLocatorType());
        entity.setLocatorValue(dto.getLocatorValue());
        entity.setDescription(dto.getDescription());
        entity.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        entity.setCreatorId(UserContext.getUserId());
        uiElementMapper.insert(entity);
        return toVO(entity, 0L);
    }

    @Override
    public UiElementVO update(Long id, UiElementDTO dto) {
        UiElement entity = getOwnedElement(id);
        String name = dto.getName().trim();
        ensureNameUnique(entity.getProjectId(), name, id);
        entity.setName(name);
        entity.setPageUrl(dto.getPageUrl());
        entity.setLocatorType(dto.getLocatorType());
        entity.setLocatorValue(dto.getLocatorValue());
        entity.setDescription(dto.getDescription());
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        uiElementMapper.updateById(entity);
        return toVO(entity, refCounts(List.of(id)).getOrDefault(id, 0L));
    }

    @Override
    public void delete(Long id) {
        getOwnedElement(id);
        long refCount = refCounts(List.of(id)).getOrDefault(id, 0L);
        if (refCount > 0) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE,
                    "该元素被 " + refCount + " 个场景步骤引用，请先解除引用后再删除");
        }
        uiElementMapper.deleteById(id);
    }

    /** 项目内元素名唯一：同项目重名返回业务错误码，不同项目可同名 */
    private void ensureNameUnique(Long projectId, String name, Long excludeId) {
        LambdaQueryWrapper<UiElement> wrapper = new LambdaQueryWrapper<UiElement>()
                .eq(UiElement::getProjectId, projectId)
                .eq(UiElement::getName, name);
        if (excludeId != null) {
            wrapper.ne(UiElement::getId, excludeId);
        }
        if (uiElementMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "同项目下已存在同名元素：" + name);
        }
    }

    private UiElement getOwnedElement(Long id) {
        UiElement entity = uiElementMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "元素不存在");
        }
        projectService.requireWrite(entity.getProjectId());
        return entity;
    }

    private Map<Long, Long> refCounts(List<Long> elementIds) {
        if (elementIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> result = new HashMap<>();
        for (Map<String, Object> row : uiStepMapper.countRefByElementIds(elementIds)) {
            Object id = row.get("element_id");
            Object count = row.get("ref_count");
            if (id instanceof Number idNum && count instanceof Number countNum) {
                result.put(idNum.longValue(), countNum.longValue());
            }
        }
        return result;
    }

    private UiElementVO toVO(UiElement entity, Long refCount) {
        UiElementVO vo = new UiElementVO();
        vo.setId(entity.getId());
        vo.setProjectId(entity.getProjectId());
        vo.setName(entity.getName());
        vo.setPageUrl(entity.getPageUrl());
        vo.setLocatorType(entity.getLocatorType());
        vo.setLocatorValue(entity.getLocatorValue());
        vo.setDescription(entity.getDescription());
        vo.setStatus(entity.getStatus());
        vo.setCreatorId(entity.getCreatorId());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        vo.setRefCount(refCount);
        return vo;
    }
}
