-- =====================================================================
-- APIGenTest 增量脚本：Web UI 自动化测试模块（元素库 / 场景 / 步骤）
-- 适用 MySQL 8.0+ | 版本 v0.7 | 2026-09-23
-- 对应文档：files/需求与设计/需求与设计文档_v3_UI自动化模块.md
--
-- 说明：
--   1. 新增 4 张表：ui_element / ui_scenario / ui_step / ui_step_result
--   2. 改造 4 处字段：execution.exec_type、scheduled_task.exec_type、
--      execution_detail.scenario_id、execution_detail.scenario_name
--   3. 本脚本幂等，重复执行自动跳过已存在的表/字段/约束
--   4. 本模块已并入 01_schema.sql（v0.6，表15~表18），本脚本用于已建库的增量升级
-- =====================================================================
USE apigentest;

-- ---------------------------------------------------------------------
-- 表15 ui_element UI 元素库表
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ui_element (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '元素ID',
  project_id    BIGINT       NOT NULL COMMENT '所属项目',
  name          VARCHAR(100) NOT NULL COMMENT '元素名称（项目内唯一）',
  page_url      VARCHAR(500) DEFAULT NULL COMMENT '所属页面（便于归类，可空）',
  locator_type  VARCHAR(20)  NOT NULL DEFAULT 'css' COMMENT '定位方式：css / xpath / text',
  locator_value VARCHAR(500) NOT NULL COMMENT '定位表达式',
  description   VARCHAR(255) DEFAULT NULL COMMENT '说明',
  status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 禁用',
  creator_id    BIGINT       DEFAULT NULL COMMENT '创建人',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_project_name (project_id, name),
  KEY idx_project_status (project_id, status),
  CONSTRAINT fk_ui_element_project FOREIGN KEY (project_id) REFERENCES project (id),
  CONSTRAINT fk_ui_element_creator FOREIGN KEY (creator_id) REFERENCES `user` (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='UI 元素库表';

-- ---------------------------------------------------------------------
-- 表16 ui_scenario UI 场景表
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ui_scenario (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '场景ID',
  project_id     BIGINT       NOT NULL COMMENT '所属项目',
  environment_id BIGINT       DEFAULT NULL COMMENT '绑定环境（提供被测站点 baseUrl 与变量）',
  name           VARCHAR(100) NOT NULL COMMENT '场景名',
  description    VARCHAR(500) DEFAULT NULL COMMENT '场景说明',
  pre_case_ids   TEXT         COMMENT '前置接口用例ID数组（JSON），执行前串行执行并注入提取变量',
  config         TEXT         COMMENT '运行配置（JSON）：browser/headless/window*/stepTimeoutMs/screenshotOnFail 等',
  status         TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 禁用',
  creator_id     BIGINT       DEFAULT NULL COMMENT '创建人',
  created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_project_status (project_id, status),
  CONSTRAINT fk_ui_scenario_project FOREIGN KEY (project_id) REFERENCES project (id),
  CONSTRAINT fk_ui_scenario_env     FOREIGN KEY (environment_id) REFERENCES environment (id),
  CONSTRAINT fk_ui_scenario_creator FOREIGN KEY (creator_id) REFERENCES `user` (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='UI 场景表';

-- ---------------------------------------------------------------------
-- 表17 ui_step UI 场景步骤表
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ui_step (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '步骤ID',
  scenario_id BIGINT       NOT NULL COMMENT '所属场景',
  seq         INT          NOT NULL COMMENT '步骤序号（场景内从 1 递增）',
  name        VARCHAR(100) DEFAULT NULL COMMENT '步骤名称（留空按类型自动生成）',
  step_type   VARCHAR(20)  NOT NULL COMMENT 'navigate / input / click / wait / assert',
  element_id  BIGINT       DEFAULT NULL COMMENT '关联元素库（页面级步骤可空）',
  params      TEXT         COMMENT '步骤参数（JSON）',
  asserts     TEXT         COMMENT '断言数组（JSON），可挂在任意步骤；assert 步骤必填',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_scenario_seq (scenario_id, seq),
  KEY idx_element_id (element_id),
  CONSTRAINT fk_ui_step_scenario FOREIGN KEY (scenario_id) REFERENCES ui_scenario (id) ON DELETE CASCADE,
  CONSTRAINT fk_ui_step_element  FOREIGN KEY (element_id) REFERENCES ui_element (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='UI 场景步骤表';

-- ---------------------------------------------------------------------
-- 表18 ui_step_result UI 步骤执行结果表
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ui_step_result (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '步骤结果ID',
  detail_id       BIGINT       NOT NULL COMMENT '所属执行明细（一场景一条）',
  execution_id    BIGINT       NOT NULL COMMENT '所属执行（冗余，便于按执行查询）',
  step_id         BIGINT       DEFAULT NULL COMMENT '步骤（步骤删除后置空）',
  seq             INT          NOT NULL COMMENT '步骤序号（快照）',
  step_name       VARCHAR(100) DEFAULT NULL COMMENT '步骤名称（快照）',
  step_type       VARCHAR(20)  NOT NULL COMMENT '步骤类型（快照）',
  status          TINYINT      NOT NULL DEFAULT 1 COMMENT '1 通过 / 2 失败 / 3 异常',
  error_message   MEDIUMTEXT   COMMENT '失败信息（含断言期望值与实际值）',
  screenshot_path VARCHAR(300) DEFAULT NULL COMMENT '截图相对路径，如 /uploads/ui-screenshot/202609/3/step-4.png',
  page_url        VARCHAR(500) DEFAULT NULL COMMENT '执行到该步骤时的页面地址',
  duration_ms     BIGINT       DEFAULT NULL COMMENT '单步耗时（毫秒）',
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
  PRIMARY KEY (id),
  KEY idx_detail_id (detail_id),
  KEY idx_execution_id (execution_id),
  CONSTRAINT fk_ui_step_result_detail FOREIGN KEY (detail_id) REFERENCES execution_detail (id),
  CONSTRAINT fk_ui_step_result_exec   FOREIGN KEY (execution_id) REFERENCES execution (id),
  CONSTRAINT fk_ui_step_result_step   FOREIGN KEY (step_id) REFERENCES ui_step (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='UI 步骤执行结果表';

-- ---------------------------------------------------------------------
-- 增量字段 1：execution.exec_type（1 接口 / 2 UI）
-- ---------------------------------------------------------------------
SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'execution' AND COLUMN_NAME = 'exec_type'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE execution ADD COLUMN exec_type TINYINT NOT NULL DEFAULT 1 COMMENT ''执行类型：1 接口 / 2 UI'' AFTER project_id',
  'SELECT ''execution.exec_type already exists'' AS skip_msg');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------
-- 增量字段 2：scheduled_task.exec_type（1 接口 / 2 UI）
-- ---------------------------------------------------------------------
SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'scheduled_task' AND COLUMN_NAME = 'exec_type'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE scheduled_task ADD COLUMN exec_type TINYINT NOT NULL DEFAULT 1 COMMENT ''执行类型：1 接口 / 2 UI'' AFTER project_id',
  'SELECT ''scheduled_task.exec_type already exists'' AS skip_msg');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------
-- 增量字段 3：execution_detail.scenario_id（UI 场景，接口执行时为空）
-- ---------------------------------------------------------------------
SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'execution_detail' AND COLUMN_NAME = 'scenario_id'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE execution_detail ADD COLUMN scenario_id BIGINT DEFAULT NULL COMMENT ''UI 场景ID（exec_type=2 时有效）'' AFTER case_id',
  'SELECT ''execution_detail.scenario_id already exists'' AS skip_msg');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------
-- 增量字段 4：execution_detail.scenario_name（场景名快照）
--   删除场景时 scenario_id 会被置空，靠该快照保证历史明细仍可读
-- ---------------------------------------------------------------------
SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'execution_detail' AND COLUMN_NAME = 'scenario_name'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE execution_detail ADD COLUMN scenario_name VARCHAR(100) DEFAULT NULL COMMENT ''UI 场景名快照（场景删除后仍可读）'' AFTER scenario_id',
  'SELECT ''execution_detail.scenario_name already exists'' AS skip_msg');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @fk_exists := (
  SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'execution_detail'
    AND CONSTRAINT_NAME = 'fk_detail_scenario'
);
SET @ddl := IF(@fk_exists = 0,
  'ALTER TABLE execution_detail ADD CONSTRAINT fk_detail_scenario FOREIGN KEY (scenario_id) REFERENCES ui_scenario (id) ON DELETE SET NULL',
  'SELECT ''fk_detail_scenario already exists'' AS skip_msg');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists := (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'execution_detail' AND INDEX_NAME = 'idx_scenario_id'
);
SET @ddl := IF(@idx_exists = 0,
  'ALTER TABLE execution_detail ADD KEY idx_scenario_id (scenario_id)',
  'SELECT ''idx_scenario_id already exists'' AS skip_msg');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
