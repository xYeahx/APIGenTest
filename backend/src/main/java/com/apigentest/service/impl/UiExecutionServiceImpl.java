package com.apigentest.service.impl;

import com.apigentest.common.BusinessException;
import com.apigentest.common.ErrorCode;
import com.apigentest.common.UserContext;
import com.apigentest.common.VariableResolver;
import com.apigentest.dto.UiRunRequestDTO;
import com.apigentest.dto.UiScopeDTO;
import com.apigentest.dto.UiScopeDTO;
import com.apigentest.entity.Environment;
import com.apigentest.entity.Execution;
import com.apigentest.entity.ExecutionDetail;
import com.apigentest.entity.UiElement;
import com.apigentest.entity.UiScenario;
import com.apigentest.entity.UiStep;
import com.apigentest.entity.UiStepResult;
import com.apigentest.mapper.EnvironmentMapper;
import com.apigentest.mapper.ExecutionDetailMapper;
import com.apigentest.mapper.ExecutionMapper;
import com.apigentest.mapper.UiElementMapper;
import com.apigentest.mapper.UiScenarioMapper;
import com.apigentest.mapper.UiStepMapper;
import com.apigentest.mapper.UiStepResultMapper;
import com.apigentest.service.ExecutionService;
import com.apigentest.service.NotificationService;
import com.apigentest.service.ProjectService;
import com.apigentest.service.UiExecutionService;
import com.apigentest.service.WebhookService;
import com.apigentest.service.ui.UiAssertEvaluator;
import com.apigentest.service.ui.UiBrowserSession;
import com.apigentest.service.ui.UiMessages;
import com.apigentest.service.ui.UiRunConfig;
import com.apigentest.service.ui.UiStepContext;
import com.apigentest.service.ui.UiStepExecutor;
import com.apigentest.service.ui.UiStepFailedException;
import com.apigentest.vo.PreCaseResultVO;
import com.apigentest.vo.UiStepResultVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * UI 执行引擎：变量上下文 -> 前置接口用例 -> 浏览器串行执行步骤 -> 步骤断言与截图 -> 场景级落库。
 * 一次 UI 执行的粒度是场景：execution_detail 一行 = 一个场景，步骤明细独立写入 ui_step_result
 */
@Service
public class UiExecutionServiceImpl implements UiExecutionService {

    private static final Logger log = LoggerFactory.getLogger(UiExecutionServiceImpl.class);

    private final ExecutionMapper executionMapper;
    private final ExecutionDetailMapper detailMapper;
    private final UiScenarioMapper uiScenarioMapper;
    private final UiStepMapper uiStepMapper;
    private final UiElementMapper uiElementMapper;
    private final UiStepResultMapper uiStepResultMapper;
    private final EnvironmentMapper environmentMapper;
    private final ProjectService projectService;
    private final ExecutionService executionService;
    private final NotificationService notificationService;
    private final WebhookService webhookService;
    private final VariableResolver variableResolver;
    private final UiAssertEvaluator assertEvaluator;
    private final ObjectMapper objectMapper;
    private final Map<String, UiStepExecutor> stepExecutors;
    private final Executor uiExecutionExecutor;

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    public UiExecutionServiceImpl(ExecutionMapper executionMapper, ExecutionDetailMapper detailMapper,
                                  UiScenarioMapper uiScenarioMapper, UiStepMapper uiStepMapper,
                                  UiElementMapper uiElementMapper, UiStepResultMapper uiStepResultMapper,
                                  EnvironmentMapper environmentMapper, ProjectService projectService,
                                  ExecutionService executionService, NotificationService notificationService,
                                  WebhookService webhookService, VariableResolver variableResolver,
                                  UiAssertEvaluator assertEvaluator, ObjectMapper objectMapper,
                                  List<UiStepExecutor> stepExecutorList,
                                  @Qualifier("uiExecutionExecutor") Executor uiExecutionExecutor) {
        this.executionMapper = executionMapper;
        this.detailMapper = detailMapper;
        this.uiScenarioMapper = uiScenarioMapper;
        this.uiStepMapper = uiStepMapper;
        this.uiElementMapper = uiElementMapper;
        this.uiStepResultMapper = uiStepResultMapper;
        this.environmentMapper = environmentMapper;
        this.projectService = projectService;
        this.executionService = executionService;
        this.notificationService = notificationService;
        this.webhookService = webhookService;
        this.variableResolver = variableResolver;
        this.assertEvaluator = assertEvaluator;
        this.objectMapper = objectMapper;
        this.stepExecutors = stepExecutorList.stream()
                .collect(Collectors.toMap(UiStepExecutor::type, Function.identity()));
        this.uiExecutionExecutor = uiExecutionExecutor;
    }

    @Override
    public Long run(Long scenarioId) {
        UiScenario scenario = uiScenarioMapper.selectById(scenarioId);
        if (scenario == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "UI 场景不存在");
        }
        projectService.requireWrite(scenario.getProjectId());
        if (scenario.getStatus() == null || scenario.getStatus() != 1) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "场景已禁用，请先启用后再执行");
        }
        Long operatorId = UserContext.getUserId();
        return start(List.of(scenario), scenario.getProjectId(), 1, operatorId,
                executionId -> notifyFinished(executionId, operatorId));
    }

    @Override
    public Long runBatch(UiRunRequestDTO dto) {
        projectService.requireWrite(dto.getProjectId());
        List<UiScenario> scenarios = resolveScenarios(dto.getProjectId(), dto.getScope());
        if (scenarios.isEmpty()) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "没有可执行的启用 UI 场景，请先创建并启用场景");
        }
        Long operatorId = UserContext.getUserId();
        return start(scenarios, dto.getProjectId(), 1, operatorId,
                executionId -> notifyFinished(executionId, operatorId));
    }

    @Override
    public Long runBySystem(Long projectId, Long operatorId, UiScopeDTO scope, int triggerType,
                            Consumer<Long> onFinished) {
        List<UiScenario> scenarios = resolveScenarios(projectId, scope);
        if (scenarios.isEmpty()) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE, "没有可执行的启用 UI 场景，请先创建并启用场景");
        }
        return start(scenarios, projectId, triggerType, operatorId, onFinished);
    }

    @Override
    public List<UiStepResultVO> stepResults(Long executionId, Long detailId) {
        ExecutionDetail detail = detailMapper.selectById(detailId);
        if (detail == null || !detail.getExecutionId().equals(executionId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "执行明细不存在");
        }
        Execution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "执行记录不存在");
        }
        projectService.requireRead(execution.getProjectId());
        return uiStepResultMapper.selectList(new LambdaQueryWrapper<UiStepResult>()
                        .eq(UiStepResult::getDetailId, detailId)
                        .orderByAsc(UiStepResult::getSeq))
                .stream().map(this::toStepResultVO).toList();
    }

    /** 创建执行记录并提交异步执行，接口立即返回 executionId */
    private Long start(List<UiScenario> scenarios, Long projectId, int triggerType, Long operatorId,
                       Consumer<Long> onFinished) {
        Execution execution = new Execution();
        execution.setProjectId(projectId);
        execution.setExecType(2);
        execution.setTriggerType(triggerType);
        execution.setStatus(0);
        execution.setTotalCases(scenarios.size());
        execution.setPassed(0);
        execution.setFailed(0);
        execution.setDurationMs(0L);
        execution.setStartedAt(LocalDateTime.now());
        execution.setOperatorId(operatorId);
        executionMapper.insert(execution);

        Long executionId = execution.getId();
        uiExecutionExecutor.execute(() -> executeAll(executionId, scenarios, onFinished));
        return executionId;
    }

    private void executeAll(Long executionId, List<UiScenario> scenarios, Consumer<Long> onFinished) {
        int passed = 0;
        int failed = 0;
        long start = System.currentTimeMillis();
        try {
            for (UiScenario scenario : scenarios) {
                ExecutionDetail detail = runScenario(executionId, scenario);
                if (detail.getStatus() == 1) {
                    passed++;
                } else {
                    failed++;
                }
                Execution partial = new Execution();
                partial.setId(executionId);
                partial.setPassed(passed);
                partial.setFailed(failed);
                executionMapper.updateById(partial);
            }
        } catch (Exception e) {
            log.error("UI 执行任务异常 executionId={}", executionId, e);
        } finally {
            Execution finish = new Execution();
            finish.setId(executionId);
            finish.setStatus(1);
            finish.setFinishedAt(LocalDateTime.now());
            finish.setDurationMs(System.currentTimeMillis() - start);
            executionMapper.updateById(finish);
            if (onFinished != null) {
                try {
                    onFinished.accept(executionId);
                } catch (Exception ex) {
                    log.error("UI 执行完成回调异常 executionId={}", executionId, ex);
                }
            }
            try {
                webhookService.sendExecutionResult(executionMapper.selectById(executionId));
            } catch (Exception ex) {
                log.error("UI 执行 Webhook 通知异常 executionId={}", executionId, ex);
            }
        }
    }

    /** 执行单个场景，返回已落库的场景级明细 */
    private ExecutionDetail runScenario(Long executionId, UiScenario scenario) {
        long start = System.currentTimeMillis();
        ExecutionDetail detail = new ExecutionDetail();
        detail.setExecutionId(executionId);
        detail.setScenarioId(scenario.getId());
        detail.setScenarioName(scenario.getName());
        detail.setRetryCount(0);

        List<UiStepResult> stepResults = new ArrayList<>();
        ScenarioOutcome outcome;
        try {
            outcome = runScenarioBody(executionId, scenario, stepResults);
        } catch (Exception e) {
            log.error("UI 场景执行异常 scenarioId={}", scenario.getId(), e);
            outcome = ScenarioOutcome.failed(3, "执行异常：" + UiMessages.rootMessage(e));
        }
        detail.setStatus(outcome.status);
        detail.setErrorMessage(outcome.failure);
        detail.setResponseText(buildTrace(stepResults));
        detail.setDurationMs(System.currentTimeMillis() - start);

        // 先落场景明细，再落步骤结果：ui_step_result.detail_id 为外键，必须先有明细行
        detailMapper.insert(detail);
        for (UiStepResult stepResult : stepResults) {
            stepResult.setDetailId(detail.getId());
            uiStepResultMapper.insert(stepResult);
        }
        return detail;
    }

    private ScenarioOutcome runScenarioBody(Long executionId, UiScenario scenario, List<UiStepResult> stepResults) {
        List<UiStep> steps = uiStepMapper.selectByScenarioOrdered(scenario.getId());
        if (steps.isEmpty()) {
            return ScenarioOutcome.failed(3, "场景未配置步骤，请先编排步骤");
        }
        Map<String, String> vars = buildVarContext(scenario);
        String preCaseFailure = runPreCases(scenario, vars);
        if (preCaseFailure != null) {
            return ScenarioOutcome.failed(2, preCaseFailure);
        }
        UiRunConfig config = UiRunConfig.from(readMap(scenario.getConfig()));
        Map<Long, UiElement> elements = loadElements(steps);

        UiBrowserSession session;
        try {
            session = new UiBrowserSession(config, Path.of(uploadDir).toAbsolutePath().normalize());
        } catch (UiStepFailedException e) {
            // 浏览器启动失败：整个场景标记异常，不产生步骤结果
            return ScenarioOutcome.failed(3, e.getMessage());
        }
        try {
            for (UiStep step : steps) {
                UiStepResult result = runStep(session, step, elements, vars, config, executionId);
                stepResults.add(result);
                if (result.getStatus() != 1) {
                    return ScenarioOutcome.failed(2, "步骤 " + result.getSeq() + "「" + result.getStepName()
                            + "」失败：" + result.getErrorMessage());
                }
            }
            return ScenarioOutcome.ok();
        } finally {
            session.close();
        }
    }

    /** 单步执行：动作 -> 断言 -> 截图与结果快照 */
    private UiStepResult runStep(UiBrowserSession session, UiStep step, Map<Long, UiElement> elements,
                                 Map<String, String> vars, UiRunConfig config, Long executionId) {
        long start = System.currentTimeMillis();
        String error = null;
        try {
            UiStepContext context = new UiStepContext(session, step, vars, elements, variableResolver, objectMapper);
            session.sleep(config.getWaitBeforeMs());
            UiStepExecutor executor = stepExecutors.get(step.getStepType());
            if (executor == null) {
                throw new UiStepFailedException("不支持的步骤类型：" + step.getStepType());
            }
            executor.execute(context);
            List<String> assertErrors = assertEvaluator.evaluate(context.asserts(), context);
            if (!assertErrors.isEmpty()) {
                error = String.join("；", assertErrors);
            }
            session.sleep(config.getWaitAfterMs());
        } catch (UiStepFailedException e) {
            error = e.getMessage();
        } catch (Exception e) {
            log.error("UI 步骤执行异常 stepId={}", step.getId(), e);
            error = "执行异常：" + UiMessages.rootMessage(e);
        }

        UiStepResult result = new UiStepResult();
        result.setExecutionId(executionId);
        result.setStepId(step.getId());
        result.setSeq(step.getSeq());
        result.setStepName(step.getName());
        result.setStepType(step.getStepType());
        result.setStatus(error == null ? 1 : 2);
        result.setErrorMessage(error);
        result.setPageUrl(session.currentUrl());
        result.setDurationMs(System.currentTimeMillis() - start);
        if ((error != null && config.isScreenshotOnFail()) || config.isScreenshotOnEveryStep()) {
            result.setScreenshotPath(session.saveScreenshot(executionId, step.getSeq()));
        }
        return result;
    }

    /** 变量上下文：环境变量 + 环境 baseUrl，优先级低于前置接口用例提取变量 */
    private Map<String, String> buildVarContext(UiScenario scenario) {
        Map<String, String> vars = new HashMap<>();
        if (scenario.getEnvironmentId() == null) {
            return vars;
        }
        Environment env = environmentMapper.selectById(scenario.getEnvironmentId());
        if (env == null || !env.getProjectId().equals(scenario.getProjectId())) {
            return vars;
        }
        variableResolver.parseEnvVars(env.getVariables(), vars);
        if (env.getBaseUrl() != null && !env.getBaseUrl().isBlank()) {
            vars.put("baseUrl", env.getBaseUrl());
        }
        return vars;
    }

    /** 串行执行前置接口用例，提取变量注入上下文；返回失败原因（null 表示通过） */
    private String runPreCases(UiScenario scenario, Map<String, String> vars) {
        List<Long> preCaseIds = readLongList(scenario.getPreCaseIds());
        if (preCaseIds.isEmpty()) {
            return null;
        }
        if (scenario.getEnvironmentId() == null) {
            return "场景绑定前置接口用例时必须选择执行环境";
        }
        for (Long caseId : preCaseIds) {
            PreCaseResultVO pre = executionService.runPreCase(caseId, scenario.getEnvironmentId());
            if (!pre.passed()) {
                return "前置接口用例执行失败：" + pre.getErrorMessage();
            }
            if (pre.getVars() != null) {
                vars.putAll(pre.getVars());
            }
        }
        return null;
    }

    /** 收集步骤与断言引用的全部元素，一次查库避免逐步查询 */
    private Map<Long, UiElement> loadElements(List<UiStep> steps) {
        Set<Long> elementIds = new HashSet<>();
        for (UiStep step : steps) {
            if (step.getElementId() != null) {
                elementIds.add(step.getElementId());
            }
            elementIds.addAll(assertElementIds(step.getAsserts()));
        }
        if (elementIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, UiElement> elements = new HashMap<>();
        for (UiElement element : uiElementMapper.selectBatchIds(elementIds)) {
            elements.put(element.getId(), element);
        }
        return elements;
    }

    private Set<Long> assertElementIds(String assertsJson) {
        Set<Long> ids = new HashSet<>();
        if (assertsJson == null || assertsJson.isBlank()) {
            return ids;
        }
        try {
            JsonNode node = objectMapper.readTree(assertsJson);
            if (node.isArray()) {
                for (JsonNode item : node) {
                    JsonNode elementId = item.get("elementId");
                    if (elementId != null && elementId.isNumber()) {
                        ids.add(elementId.asLong());
                    }
                }
            }
        } catch (Exception e) {
            log.debug("断言 JSON 解析失败，跳过元素收集");
        }
        return ids;
    }

    private List<UiScenario> resolveScenarios(Long projectId, UiScopeDTO scope) {
        String type = (scope == null || scope.getType() == null || scope.getType().isBlank())
                ? "all" : scope.getType().trim();
        if (!"scenarioIds".equals(type)) {
            return uiScenarioMapper.selectList(new LambdaQueryWrapper<UiScenario>()
                    .eq(UiScenario::getProjectId, projectId)
                    .eq(UiScenario::getStatus, 1)
                    .orderByAsc(UiScenario::getId));
        }
        List<Long> scenarioIds = scope.getScenarioIds();
        if (scenarioIds == null || scenarioIds.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "请选择要执行的 UI 场景");
        }
        List<UiScenario> scenarios = uiScenarioMapper.selectBatchIds(scenarioIds);
        if (scenarios.size() != scenarioIds.size()) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "部分 UI 场景不存在或已被删除");
        }
        for (UiScenario scenario : scenarios) {
            if (!scenario.getProjectId().equals(projectId)) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "场景不属于该项目：" + scenario.getName());
            }
            if (scenario.getStatus() == null || scenario.getStatus() != 1) {
                throw new BusinessException(ErrorCode.ILLEGAL_STATE, "场景已禁用，请先启用后再执行：" + scenario.getName());
            }
        }
        return scenarios;
    }

    private String buildTrace(List<UiStepResult> stepResults) {
        StringBuilder trace = new StringBuilder();
        for (UiStepResult result : stepResults) {
            trace.append("步骤 ").append(result.getSeq()).append(' ').append(result.getStepName())
                    .append(result.getStatus() == 1 ? " 通过" : " 失败")
                    .append("（").append(result.getDurationMs()).append("ms）");
            if (result.getStatus() != 1) {
                trace.append("：").append(result.getErrorMessage());
            }
            if (result.getScreenshotPath() != null) {
                trace.append(" [截图 ").append(result.getScreenshotPath()).append(']');
            }
            trace.append('\n');
        }
        return trace.toString();
    }

    private UiStepResultVO toStepResultVO(UiStepResult result) {
        UiStepResultVO vo = new UiStepResultVO();
        vo.setId(result.getId());
        vo.setDetailId(result.getDetailId());
        vo.setExecutionId(result.getExecutionId());
        vo.setStepId(result.getStepId());
        vo.setSeq(result.getSeq());
        vo.setStepName(result.getStepName());
        vo.setStepType(result.getStepType());
        vo.setStatus(result.getStatus());
        vo.setErrorMessage(result.getErrorMessage());
        vo.setScreenshotPath(result.getScreenshotPath());
        vo.setPageUrl(result.getPageUrl());
        vo.setDurationMs(result.getDurationMs());
        vo.setCreatedAt(result.getCreatedAt());
        return vo;
    }

    private void notifyFinished(Long executionId, Long operatorId) {
        try {
            Execution execution = executionMapper.selectById(executionId);
            if (execution == null || operatorId == null) {
                return;
            }
            int total = execution.getTotalCases() == null ? 0 : execution.getTotalCases();
            int passed = execution.getPassed() == null ? 0 : execution.getPassed();
            int failed = execution.getFailed() == null ? 0 : execution.getFailed();
            double rate = total == 0 ? 0.0 : Math.round(passed * 1000.0 / total) / 10.0;
            String content = String.format("UI 场景共 %d 个，通过 %d，失败 %d，通过率 %.1f%%",
                    total, passed, failed, rate);
            notificationService.notify(operatorId, "execution", "UI 执行完成", content, executionId);
        } catch (Exception e) {
            log.error("UI 执行完成通知发送失败 executionId={}", executionId, e);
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

    private List<Long> readLongList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Long>>() { });
        } catch (Exception e) {
            return List.of();
        }
    }

    /** 场景执行结论：status 1 通过 / 2 失败 / 3 异常，failure 为 null 表示通过 */
    private static final class ScenarioOutcome {

        private final int status;
        private final String failure;

        private ScenarioOutcome(int status, String failure) {
            this.status = status;
            this.failure = failure;
        }

        static ScenarioOutcome ok() {
            return new ScenarioOutcome(1, null);
        }

        static ScenarioOutcome failed(int status, String failure) {
            return new ScenarioOutcome(status, failure);
        }
    }
}
