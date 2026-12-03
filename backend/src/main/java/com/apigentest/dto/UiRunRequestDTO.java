package com.apigentest.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UiRunRequestDTO {

    @NotNull(message = "projectId 不能为空")
    private Long projectId;

    @NotNull(message = "scope 不能为空")
    private UiScopeDTO scope;
}
