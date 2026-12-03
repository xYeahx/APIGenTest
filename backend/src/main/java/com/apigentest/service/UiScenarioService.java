package com.apigentest.service;

import com.apigentest.dto.UiScenarioDTO;
import com.apigentest.dto.UiStepsSaveDTO;
import com.apigentest.vo.UiScenarioVO;
import com.apigentest.vo.UiStepVO;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.util.List;

public interface UiScenarioService {

    Page<UiScenarioVO> list(Long projectId, String keyword, long page, long size);

    UiScenarioVO create(UiScenarioDTO dto);

    /** 场景详情，含有序步骤列表 */
    UiScenarioVO detail(Long id);

    UiScenarioVO update(Long id, UiScenarioDTO dto);

    /** 删除场景：级联清理步骤，保留执行历史与步骤结果 */
    void delete(Long id);

    /** 步骤全量保存：按提交顺序重排 seq，空数组表示清空 */
    List<UiStepVO> saveSteps(Long id, UiStepsSaveDTO dto);
}
