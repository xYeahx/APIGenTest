package com.apigentest.service;

import com.apigentest.dto.UiElementDTO;
import com.apigentest.vo.UiElementVO;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

public interface UiElementService {

    /** 元素列表（关键字匹配名称/定位表达式/所属页面），需项目读权限 */
    Page<UiElementVO> list(Long projectId, String keyword, long page, long size);

    UiElementVO create(UiElementDTO dto);

    UiElementVO update(Long id, UiElementDTO dto);

    /** 删除元素：被步骤引用时拒绝删除并给出引用数量 */
    void delete(Long id);
}
