-- 案件函件结构化内容、份数及取件信息升级（MySQL 8）。
-- 前提：基础表、案件生命周期表及申请审核升级已完成，case_letter 已存在。
-- 12种内置函件共用case_letter字段；接口使用content对象，数据库按字段平铺保存。
-- 保留旧recipient_name收件方语义，不改写既有内容、审核状态或地址。
-- 新字段均允许NULL；copies的历史默认值为1，历史未录入取件方式仍为空。
-- 可在同一连接中整段重复执行；仅补齐缺失列，不执行字典、权限或业务数据迁移。

SET NAMES utf8mb4;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'client_name'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN client_name varchar(200) DEFAULT NULL COMMENT ''函件内容：委托人''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'law_firm_name'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN law_firm_name varchar(200) DEFAULT NULL COMMENT ''函件内容：律所名称''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'lawyer_name'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN lawyer_name varchar(200) DEFAULT NULL COMMENT ''函件内容：律师姓名，多个姓名以顿号分隔''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'cause'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN cause varchar(500) DEFAULT NULL COMMENT ''函件内容：案由''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'appellant'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN appellant varchar(200) DEFAULT NULL COMMENT ''函件内容：申诉人''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'defendant_name'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN defendant_name varchar(200) DEFAULT NULL COMMENT ''函件内容：被告人、犯罪嫌疑人或上诉人''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'agency_item'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN agency_item varchar(20) DEFAULT NULL COMMENT ''函件内容：代理事项项次''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'agency_authority'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN agency_authority varchar(1000) DEFAULT NULL COMMENT ''函件内容：代理权限''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'case_stage'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN case_stage varchar(32) DEFAULT NULL COMMENT ''函件内容：案件阶段编码，investigation/prosecution/first_instance/second_instance/protest/appeal/retrial/execution''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'recipient_organization'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN recipient_organization varchar(200) DEFAULT NULL COMMENT ''函件内容：收函单位，与快递收件人分别保存''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'investigation_matter'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN investigation_matter varchar(1000) DEFAULT NULL COMMENT ''函件内容：调查事项''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'issue_date'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN issue_date date DEFAULT NULL COMMENT ''函件内容：出函日期''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'valid_until'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN valid_until date DEFAULT NULL COMMENT ''函件内容：有效期截止日期''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'lawyer_phone'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN lawyer_phone varchar(30) DEFAULT NULL COMMENT ''函件内容：律师电话''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'people_count'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN people_count varchar(10) DEFAULT NULL COMMENT ''函件内容：人数，正整数''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'specific_matter'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN specific_matter varchar(1000) DEFAULT NULL COMMENT ''函件内容：具体事宜''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'lawyer_contact'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN lawyer_contact varchar(500) DEFAULT NULL COMMENT ''函件内容：律师通讯地址或联系方式''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'appraisal_matter'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN appraisal_matter varchar(1000) DEFAULT NULL COMMENT ''函件内容：鉴定、勘验事项''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'existing_problem'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN existing_problem varchar(1000) DEFAULT NULL COMMENT ''函件内容：存在的问题''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'meeting_location'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN meeting_location varchar(500) DEFAULT NULL COMMENT ''函件内容：会见地点''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'party_name'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN party_name varchar(200) DEFAULT NULL COMMENT ''函件内容：当事人''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'custom_content'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN custom_content varchar(2000) DEFAULT NULL COMMENT ''其他或自定义函件内容''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'copies'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN copies int DEFAULT 1 COMMENT ''函件份数，新申请为1至9999，历史记录默认1''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'delivery_method'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN delivery_method varchar(24) DEFAULT NULL COMMENT ''取件方式：pickup-自取，express-快递；历史未录入时为空''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'pickup_location'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN pickup_location varchar(500) DEFAULT NULL COMMENT ''申请时手动填写的自取地点快照''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'delivery_recipient_name'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN delivery_recipient_name varchar(100) DEFAULT NULL COMMENT ''快递收件人姓名快照''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'delivery_recipient_phone'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN delivery_recipient_phone varchar(30) DEFAULT NULL COMMENT ''快递收件人联系电话快照''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;

SET @case_letter_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'delivery_recipient_address'
);
SET @case_letter_upgrade_sql = IF(@case_letter_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN delivery_recipient_address varchar(500) DEFAULT NULL COMMENT ''快递完整收件地址快照''', 'SELECT 1');
PREPARE case_letter_upgrade_stmt FROM @case_letter_upgrade_sql;
EXECUTE case_letter_upgrade_stmt;
DEALLOCATE PREPARE case_letter_upgrade_stmt;
