-- =====================================================================
-- APIGenTest 增量脚本：用户令牌版本（user.token_version）
-- 适用 MySQL 8.0+ | 版本 v0.6
-- 全新安装无需执行本脚本（01_schema.sql 已包含该字段）
-- 已执行过的环境重复执行会自动跳过（幂等）
-- 作用：退出登录 / 管理员重置密码时 token_version + 1，
--       使该用户此前签发的所有 JWT 立即失效（真正的服务端吊销）
-- =====================================================================
USE apigentest;

SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'token_version'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE `user` ADD COLUMN token_version INT NOT NULL DEFAULT 1 COMMENT ''令牌版本：+1 使该用户已签发的 JWT 全部失效'' AFTER status',
  'SELECT ''user.token_version already exists'' AS skip_msg');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
