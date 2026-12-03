package com.apigentest.vo;

import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * UI 场景接口前置的执行结果：状态 + 失败原因 + 提取到的变量
 */
@Data
public class PreCaseResultVO {

    /** 1 通过 / 2 失败 / 3 异常 */
    private Integer status;

    private String errorMessage;

    /** 提取到的变量（已含环境变量与 baseUrl） */
    private Map<String, String> vars;

    public PreCaseResultVO() {
    }

    public PreCaseResultVO(Integer status, String errorMessage, Map<String, String> vars) {
        this.status = status;
        this.errorMessage = errorMessage;
        this.vars = vars == null ? new HashMap<>() : vars;
    }

    public static PreCaseResultVO failed(String message) {
        return new PreCaseResultVO(3, message, new HashMap<>());
    }

    public boolean passed() {
        return status != null && status == 1;
    }
}
