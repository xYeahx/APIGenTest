package com.apigentest.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 步骤全量保存：前端排序后整体提交，空数组表示清空步骤
 */
@Data
public class UiStepsSaveDTO {

    @NotNull(message = "steps 不能为空")
    @Valid
    private List<UiStepDTO> steps;
}
