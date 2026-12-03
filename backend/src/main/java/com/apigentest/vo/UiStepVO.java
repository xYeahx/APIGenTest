package com.apigentest.vo;

import com.apigentest.dto.UiAssertDTO;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class UiStepVO {

    private Long id;

    private Long scenarioId;

    private Integer seq;

    private String name;

    private String stepType;

    private Long elementId;

    /** 元素名（列表展示用） */
    private String elementName;

    private Map<String, Object> params;

    private List<UiAssertDTO> asserts;
}
