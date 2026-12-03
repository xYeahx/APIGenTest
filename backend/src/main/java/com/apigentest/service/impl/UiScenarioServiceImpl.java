package com.apigentest.service.impl;

import com.apigentest.common.BusinessException;
import com.apigentest.common.ErrorCode;
import com.apigentest.common.UserContext;
import com.apigentest.dto.UiAssertDTO;
import com.apigentest.dto.UiScenarioDTO;
import com.apigentest.dto.UiStepDTO;
import com.apigentest.dto.UiStepsSaveDTO;
import com.apigentest.entity.Environment;
import com.apigentest.entity.UiElement;
import com.apigentest.entity.UiScenario;
import com.apigentest.entity.UiStep;
import com.apigentest.mapper.EnvironmentMapper;
import com.apigentest.mapper.UiElementMapper;
import com.apigentest.mapper.UiScenarioMapper;
import com.apigentest.mapper.UiStepMapper;
import com.apigentest.service.ProjectService;
import com.apigentest.service.UiScenarioService;
import com.apigentest.vo.UiScenarioVO;
import com.apigentest.vo.UiStepVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class UiScenarioServiceImpl implements UiScenarioService {

    /** 步骤类型中文名，用于步骤留空时自动命名 */
    private static final Map<String, String> STEP_TYPE_NAMES = Map.of(
            "navigate", "打开页面",
            "input", "输入",
            "click", "点击",
            "wait", "等待",
            "assert", "断言");

    private static final Set<String> ELEMENT_ASSERT_TYPES =
            Set.of("element_exists", "element_text", "element_attr");

    /** 运行配置默认值（对应设计文档 4.3） */
    private static final Map<String, Object> DEFAULT_CONFIG = defaultConfig();

    private final UiScenarioMapper uiScenarioMapper;
    private final UiStepMapper uiStepMapper;
    private final UiElementMapper uiElementMapper;
    private final EnvironmentMapper environmentMapper;
    private final ProjectService projectService;
    private final ObjectMapper objectMapper;

    public UiScenarioServiceImpl(UiScenarioMapper uiScenarioMapper, UiStepMapper uiStepMapper,
                                 UiElementMapper uiElementMapper, EnvironmentMapper environmentMapper,
                                 ProjectService projectService, ObjectMapper objectMapper) {
        this.uiScenarioMapper = uiScenarioMapper;
        this.uiStepMapper = uiStepMapper;
        this.uiElementMapper = uiElementMapper;
        this.environmentMapper = environmentMapper;
        this.projectService = projectService;
        this.objectMapper = objectMapper;
    }

    @Override
    public Page<UiScenarioVO> list(Long projectId, String keyword, long page, long size) {
        projectService.requireRead(projectId);
        LambdaQueryWrapper<UiScenario> wrapper = new LambdaQueryWrapper<UiScenario>()
                .eq(UiScenario::getProjectId, projectId)
                .orderByDesc(UiScenario::getId);
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like(UiScenario::getName, keyword.trim());
        }
        Page<UiScenario> entityPage = uiScenarioMapper.selectPage(new Page<>(Math.max(page, 1), size), wrapper);
        List<UiScenario> records = entityPage.getRecords();
        List<Long> scenarioIds = records.stream().map(UiScenario::getId).toList();
        Map<Long, Long> stepCounts = stepCounts(scenarioIds);
        Map<Long, Map<String, Object>> lastRuns = lastRuns(scenarioIds);
        Map<Long, String> envNames = envNames(records.stream().map(UiScenario::getEnvironmentId).toList());

        Page<UiScenarioVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        voPage.setRecords(records.stream().map(entity -> {
            UiScenarioVO vo = toVO(entity);
            vo.setStepCount(stepCounts.getOrDefault(entity.getId(), 0L).intValue());
            vo.setEnvironmentName(envNames.get(entity.getEnvironmentId()));
            Map<String, Object> lastRun = lastRuns.get(entity.getId());
            if (lastRun != null) {
                vo.setLastStatus(intValue(lastRun.get("status")));
                vo.setLastRunAt(localDateTimeValue(lastRun.get("finished_at")));
            }
            return vo;
        }).toList());
        return voPage;
    }

    @Override
    public UiScenarioVO create(UiScenarioDTO dto) {
        if (dto.getProjectId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "projectId 不能为空");
        }
        projectService.requireWrite(dto.getProjectId());
        validateEnvironment(dto.getProjectId(), dto.getEnvironmentId());
        UiScenario entity = new UiScenario();
        entity.setProjectId(dto.getProjectId());
        entity.setEnvironmentId(dto.getEnvironmentId());
        entity.setName(dto.getName().trim());
        entity.setDescription(dto.getDescription());
        entity.setPreCaseIds(writeJson(dto.getPreCaseIds()));
        entity.setConfig(writeJson(mergeConfig(dto.getConfig())));
        entity.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        entity.setCreatorId(UserContext.getUserId());
        uiScenarioMapper.insert(entity);
        UiScenarioVO vo = toVO(entity);
        vo.setStepCount(0);
        return vo;
    }

    @Override
    public UiScenarioVO detail(Long id) {
        UiScenario entity = getReadableScenario(id);
        UiScenarioVO vo = toVO(entity);
        vo.setEnvironmentName(envName(entity.getEnvironmentId()));
        List<UiStep> steps = uiStepMapper.selectByScenarioOrdered(id);
        vo.setStepCount(steps.size());
        vo.setSteps(toStepVOs(steps));
        return vo;
    }

    @Override
    public UiScenarioVO update(Long id, UiScenarioDTO dto) {
        UiScenario entity = getWritableScenario(id);
        validateEnvironment(entity.getProjectId(), dto.getEnvironmentId());
        entity.setEnvironmentId(dto.getEnvironmentId());
        entity.setName(dto.getName().trim());
        entity.setDescription(dto.getDescription());
        entity.setPreCaseIds(writeJson(dto.getPreCaseIds()));
        entity.setConfig(writeJson(mergeConfig(dto.getConfig())));
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        uiScenarioMapper.updateById(entity);
        return detail(id);
    }

    /**
     * 删除场景：级联清理步骤（ui_step），执行历史与步骤结果保留。
     * execution_detail.scenario_id 由外键置空，场景名靠 scenario_name 快照继续可读；
     * ui_step_result.step_id 同步置空，靠 seq / step_name / step_type 快照保留历史。
     */
    @Override
    public void delete(Long id) {
        getWritableScenario(id);
        uiStepMapper.delete(new LambdaQueryWrapper<UiStep>().eq(UiStep::getScenarioId, id));
        uiScenarioMapper.deleteById(id);
    }

    @Override
    public List<UiStepVO> saveSteps(Long id, UiStepsSaveDTO dto) {
        UiScenario scenario = getWritableScenario(id);
        List<UiStepDTO> steps = dto.getSteps() == null ? List.of() : dto.getSteps();
        validateSteps(scenario.getProjectId(), steps);
        uiStepMapper.delete(new LambdaQueryWrapper<UiStep>().eq(UiStep::getScenarioId, id));
        List<UiStep> saved = new ArrayList<>();
        int seq = 1;
        for (UiStepDTO step : steps) {
            UiStep entity = new UiStep();
            entity.setScenarioId(id);
            entity.setSeq(seq++);
            entity.setName(resolveStepName(step));
            entity.setStepType(step.getStepType());
            entity.setElementId(step.getElementId());
            entity.setParams(writeJson(step.getParams() == null ? Map.of() : step.getParams()));
            entity.setAsserts(writeJson(step.getAsserts() == null ? List.of() : step.getAsserts()));
            uiStepMapper.insert(entity);
            saved.add(entity);
        }
        return toStepVOs(saved);
    }

    /** 步骤校验：序号不重复、引用元素属于本项目、各类型必填项完整 */
    private void validateSteps(Long projectId, List<UiStepDTO> steps) {
        Set<Integer> seqs = new HashSet<>();
        Set<Long> elementIds = new HashSet<>();
        for (UiStepDTO step : steps) {
            if (!seqs.add(step.getSeq())) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "步骤序号重复：" + step.getSeq());
            }
            if (step.getElementId() != null) {
                elementIds.add(step.getElementId());
            }
            validateStepPayload(step);
        }
        if (elementIds.isEmpty()) {
            return;
        }
        List<UiElement> elements = uiElementMapper.selectBatchIds(elementIds);
        Set<Long> found = elements.stream().map(UiElement::getId).collect(Collectors.toSet());
        boolean allInProject = elements.stream().allMatch(e -> e.getProjectId().equals(projectId));
        if (found.size() != elementIds.size() || !allInProject) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "步骤引用的元素不存在或不属于该项目");
        }
    }

    private void validateStepPayload(UiStepDTO step) {
        String type = step.getStepType();
        String typeName = STEP_TYPE_NAMES.getOrDefault(type, type);
        if (("input".equals(type) || "click".equals(type)) && step.getElementId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, typeName + "步骤必须选择元素");
        }
        if ("navigate".equals(type)) {
            Object url = step.getParams() == null ? null : step.getParams().get("url");
            if (url == null || url.toString().isBlank()) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "打开页面步骤必须填写 url");
            }
        }
        if ("assert".equals(type) && (step.getAsserts() == null || step.getAsserts().isEmpty())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "断言步骤必须至少配置一条断言");
        }
        if (step.getAsserts() != null) {
            for (UiAssertDTO assertItem : step.getAsserts()) {
                if (ELEMENT_ASSERT_TYPES.contains(assertItem.getType())
                        && assertItem.getElementId() == null && step.getElementId() == null) {
                    throw new BusinessException(ErrorCode.PARAM_INVALID,
                            "断言 " + assertItem.getType() + " 需要指定元素");
                }
            }
        }
    }

    private String resolveStepName(UiStepDTO step) {
        if (step.getName() != null && !step.getName().isBlank()) {
            return step.getName().trim();
        }
        return STEP_TYPE_NAMES.getOrDefault(step.getStepType(), step.getStepType());
    }

    private void validateEnvironment(Long projectId, Long environmentId) {
        if (environmentId == null) {
            return;
        }
        Environment env = environmentMapper.selectById(environmentId);
        if (env == null || !env.getProjectId().equals(projectId)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "环境不存在或不属于该项目");
        }
    }

    private UiScenario getReadableScenario(Long id) {
        UiScenario entity = uiScenarioMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "UI 场景不存在");
        }
        projectService.requireRead(entity.getProjectId());
        return entity;
    }

    private UiScenario getWritableScenario(Long id) {
        UiScenario entity = uiScenarioMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "UI 场景不存在");
        }
        projectService.requireWrite(entity.getProjectId());
        return entity;
    }

    private Map<Long, Long> stepCounts(List<Long> scenarioIds) {
        if (scenarioIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (Map<String, Object> row : uiStepMapper.countByScenarioIds(scenarioIds)) {
            Object id = row.get("scenario_id");
            Object count = row.get("step_count");
            if (id instanceof Number idNum && count instanceof Number countNum) {
                counts.put(idNum.longValue(), countNum.longValue());
            }
        }
        return counts;
    }

    private Map<Long, Map<String, Object>> lastRuns(List<Long> scenarioIds) {
        if (scenarioIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Map<String, Object>> result = new HashMap<>();
        for (Map<String, Object> row : uiScenarioMapper.selectLastRun(scenarioIds)) {
            Object id = row.get("scenario_id");
            if (id instanceof Number idNum) {
                result.put(idNum.longValue(), row);
            }
        }
        return result;
    }

    private Map<Long, String> envNames(List<Long> environmentIds) {
        List<Long> ids = environmentIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, String> names = new HashMap<>();
        for (Environment env : environmentMapper.selectBatchIds(ids)) {
            names.put(env.getId(), env.getName());
        }
        return names;
    }

    /** 单个环境名，环境ID为空时返回 null（List.of 不接受 null 元素，需单独判空） */
    private String envName(Long environmentId) {
        if (environmentId == null) {
            return null;
        }
        return envNames(List.of(environmentId)).get(environmentId);
    }

    private Map<Long, String> elementNames(List<Long> elementIds) {
        List<Long> ids = elementIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, String> names = new HashMap<>();
        for (UiElement element : uiElementMapper.selectBatchIds(ids)) {
            names.put(element.getId(), element.getName());
        }
        return names;
    }

    private List<UiStepVO> toStepVOs(List<UiStep> steps) {
        Map<Long, String> elementNames = elementNames(steps.stream().map(UiStep::getElementId).toList());
        List<UiStepVO> result = new ArrayList<>();
        for (UiStep step : steps) {
            UiStepVO vo = new UiStepVO();
            vo.setId(step.getId());
            vo.setScenarioId(step.getScenarioId());
            vo.setSeq(step.getSeq());
            vo.setName(step.getName());
            vo.setStepType(step.getStepType());
            vo.setElementId(step.getElementId());
            vo.setElementName(elementNames.get(step.getElementId()));
            vo.setParams(readMap(step.getParams()));
            vo.setAsserts(readAsserts(step.getAsserts()));
            result.add(vo);
        }
        return result;
    }

    private UiScenarioVO toVO(UiScenario entity) {
        UiScenarioVO vo = new UiScenarioVO();
        vo.setId(entity.getId());
        vo.setProjectId(entity.getProjectId());
        vo.setEnvironmentId(entity.getEnvironmentId());
        vo.setName(entity.getName());
        vo.setDescription(entity.getDescription());
        vo.setPreCaseIds(readLongList(entity.getPreCaseIds()));
        vo.setConfig(readMap(entity.getConfig()));
        vo.setStatus(entity.getStatus());
        vo.setCreatorId(entity.getCreatorId());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }

    private static Map<String, Object> defaultConfig() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("browser", "chrome");
        config.put("headless", true);
        config.put("windowWidth", 1280);
        config.put("windowHeight", 720);
        config.put("stepTimeoutMs", 15000);
        config.put("waitBeforeMs", 0);
        config.put("waitAfterMs", 0);
        config.put("screenshotOnFail", true);
        config.put("screenshotOnEveryStep", false);
        config.put("ignoreCertError", true);
        return Collections.unmodifiableMap(config);
    }

    /** 用户配置合并到默认值之上，保证执行期配置项完整 */
    private Map<String, Object> mergeConfig(Map<String, Object> input) {
        Map<String, Object> merged = new LinkedHashMap<>(DEFAULT_CONFIG);
        if (input != null) {
            input.forEach((key, value) -> {
                if (key != null && value != null) {
                    merged.put(key, value);
                }
            });
        }
        return merged;
    }

    private String writeJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "参数无法序列化为 JSON");
        }
    }

    private List<Long> readLongList(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Long>>() { });
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() { });
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private List<UiAssertDTO> readAsserts(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<UiAssertDTO>>() { });
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private Integer intValue(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }

    private LocalDateTime localDateTimeValue(Object value) {
        if (value instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        return null;
    }
}
