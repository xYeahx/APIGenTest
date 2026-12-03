package com.apigentest.mapper;

import com.apigentest.entity.UiScenario;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Mapper
public interface UiScenarioMapper extends BaseMapper<UiScenario> {

    /**
     * 场景最近一次执行状态（exec_type=2）
     * 返回 scenario_id / status / finished_at；场景删除后 scenario_id 置空，历史不再归入该场景
     */
    @Select("<script>"
            + "SELECT d.scenario_id AS scenario_id, d.status AS status, e.finished_at AS finished_at "
            + "FROM execution_detail d JOIN execution e ON e.id = d.execution_id "
            + "WHERE e.exec_type = 2 AND d.scenario_id IN "
            + "<foreach collection='scenarioIds' item='sid' open='(' separator=',' close=')'>#{sid}</foreach> "
            + "AND e.id = ("
            + "  SELECT MAX(e2.id) FROM execution_detail d2 JOIN execution e2 ON e2.id = d2.execution_id "
            + "  WHERE d2.scenario_id = d.scenario_id AND e2.exec_type = 2"
            + ") "
            + "</script>")
    List<Map<String, Object>> selectLastRun(@Param("scenarioIds") Collection<Long> scenarioIds);
}
