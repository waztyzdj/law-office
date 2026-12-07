-- 在目标业务库执行。字段已存在时跳过，历史文件关系的用途默认为 NULL。
SET @case_biz_purpose_exists = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'sys_file_relation'
      AND COLUMN_NAME = 'biz_purpose'
);
SET @case_biz_purpose_sql = IF(
    @case_biz_purpose_exists = 0,
    'ALTER TABLE `sys_file_relation` ADD COLUMN `biz_purpose` varchar(32) DEFAULT NULL COMMENT ''业务文件用途'' AFTER `biz_id`',
    'SELECT 1'
);
PREPARE case_biz_purpose_stmt FROM @case_biz_purpose_sql;
EXECUTE case_biz_purpose_stmt;
DEALLOCATE PREPARE case_biz_purpose_stmt;
