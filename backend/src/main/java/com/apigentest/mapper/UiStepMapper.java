package com.apigentest.mapper;

import com.apigentest.entity.UiStep;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Mapper
public interface UiStepMapper extends BaseMapper<UiStep> {

    /** 场景内步骤按序号升序 */
    @Select("SELECT * FROM ui_step WHERE scenario_id = #{scenarioId} ORDER BY seq ASC, id ASC")
    List<UiStep> selectByScenarioOrdered(@Param("scenarioId") Long scenarioId);

    /** 元素被步骤引用次数，返回 element_id / ref_count（列表展示与删除保护共用） */
    @Select("<script>"
            + "SELECT element_id AS element_id, COUNT(*) AS ref_count FROM ui_step "
            + "WHERE element_id IN "
            + "<foreach collection='elementIds' item='eid' open='(' separator=',' close=')'>#{eid}</foreach> "
            + "GROUP BY element_id"
            + "</script>")
    List<Map<String, Object>> countRefByElementIds(@Param("elementIds") Collection<Long> elementIds);

    /** 各场景步骤数，返回 scenario_id / step_count */
    @Select("<script>"
            + "SELECT scenario_id AS scenario_id, COUNT(*) AS step_count FROM ui_step "
            + "WHERE scenario_id IN "
            + "<foreach collection='scenarioIds' item='sid' open='(' separator=',' close=')'>#{sid}</foreach> "
            + "GROUP BY scenario_id"
            + "</script>")
    List<Map<String, Object>> countByScenarioIds(@Param("scenarioIds") Collection<Long> scenarioIds);
}
