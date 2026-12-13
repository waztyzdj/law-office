-- 案件合同、函件及发票申请审核增量。先执行案件模块及 case_lifecycle_workbench_upgrade.sql。
-- 可重复执行；保留既有业务数据。原合同获取申请默认进入待审核，审核通过后才授权下载。
-- 发票审核通过仅记 approved，实际开票仍以 issued 及财务事实为准。

-- case_contract_application
SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_contract_application' AND COLUMN_NAME = 'application_status'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_contract_application ADD COLUMN application_status varchar(24) NOT NULL DEFAULT ''pending'' COMMENT ''申请状态：pending-待风控审核，approved-已通过，rejected-已退回；通过后方可下载''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_contract_application' AND COLUMN_NAME = 'revision'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_contract_application ADD COLUMN revision bigint NOT NULL DEFAULT 0 COMMENT ''申请审核并发版本号''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_contract_application' AND COLUMN_NAME = 'reviewer_user_id'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_contract_application ADD COLUMN reviewer_user_id varchar(64) DEFAULT NULL COMMENT ''审核人用户ID''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_contract_application' AND COLUMN_NAME = 'reviewer_name'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_contract_application ADD COLUMN reviewer_name varchar(100) DEFAULT NULL COMMENT ''审核人姓名快照''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_contract_application' AND COLUMN_NAME = 'reviewed_at'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_contract_application ADD COLUMN reviewed_at datetime DEFAULT NULL COMMENT ''审核时间''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_contract_application' AND COLUMN_NAME = 'review_comment'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_contract_application ADD COLUMN review_comment varchar(2000) DEFAULT NULL COMMENT ''审核意见，退回时必填''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_index_exists = (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_contract_application' AND INDEX_NAME = 'idx_case_contract_application_review'
);
SET @case_application_ddl = IF(@case_application_index_exists = 0,
    'ALTER TABLE case_contract_application ADD INDEX idx_case_contract_application_review (tenant_id,application_status,delete_flag,applied_at,reviewer_user_id)', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

-- case_letter
SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'revision'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN revision bigint NOT NULL DEFAULT 0 COMMENT ''申请审核并发版本号''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'reviewer_user_id'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN reviewer_user_id varchar(64) DEFAULT NULL COMMENT ''审核人用户ID''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'reviewer_name'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN reviewer_name varchar(100) DEFAULT NULL COMMENT ''审核人姓名快照''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'reviewed_at'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN reviewed_at datetime DEFAULT NULL COMMENT ''审核时间''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND COLUMN_NAME = 'review_comment'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_letter ADD COLUMN review_comment varchar(2000) DEFAULT NULL COMMENT ''审核意见，退回时必填''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_index_exists = (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_letter' AND INDEX_NAME = 'idx_case_letter_review'
);
SET @case_application_ddl = IF(@case_application_index_exists = 0,
    'ALTER TABLE case_letter ADD INDEX idx_case_letter_review (tenant_id,letter_status,delete_flag,applied_at,reviewer_user_id)', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

-- case_invoice
SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'party_id'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN party_id varchar(64) DEFAULT NULL COMMENT ''本案委托人ID''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'identity_number'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN identity_number varchar(128) DEFAULT NULL COMMENT ''申请时身份证号或税务登记号快照''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'general_taxpayer'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN general_taxpayer tinyint DEFAULT NULL COMMENT ''是否一般纳税人：1-是，0-否''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'contact_address'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN contact_address varchar(200) DEFAULT NULL COMMENT ''联系地址''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'contact_phone'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN contact_phone varchar(45) DEFAULT NULL COMMENT ''联系电话''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'quantity'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN quantity int DEFAULT NULL COMMENT ''服务项目数量''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'unit'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN unit varchar(64) DEFAULT NULL COMMENT ''服务项目单位''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'specification'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN specification varchar(128) DEFAULT NULL COMMENT ''规格型号''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'paid'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN paid tinyint DEFAULT NULL COMMENT ''是否已缴款：1-是，0-否''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'payer'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN payer varchar(100) DEFAULT NULL COMMENT ''付款人''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'paid_at'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN paid_at date DEFAULT NULL COMMENT ''付款日期''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'email'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN email varchar(100) DEFAULT NULL COMMENT ''邮箱''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'contract_id'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN contract_id varchar(64) DEFAULT NULL COMMENT ''本案已审核正式合同ID''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'pickup_location'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN pickup_location varchar(200) DEFAULT NULL COMMENT ''自取地点''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'recipient_name'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN recipient_name varchar(100) DEFAULT NULL COMMENT ''收件人''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'recipient_phone'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN recipient_phone varchar(45) DEFAULT NULL COMMENT ''收件手机号''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'province'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN province varchar(64) DEFAULT NULL COMMENT ''省份''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'city'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN city varchar(64) DEFAULT NULL COMMENT ''城市''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'district'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN district varchar(64) DEFAULT NULL COMMENT ''区县''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'detail_address'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN detail_address varchar(255) DEFAULT NULL COMMENT ''详细地址''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'postal_code'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN postal_code varchar(20) DEFAULT NULL COMMENT ''邮政编码''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'finance_remark'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN finance_remark varchar(1000) DEFAULT NULL COMMENT ''申请人给财务的附言''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'revision'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN revision bigint NOT NULL DEFAULT 0 COMMENT ''申请审核并发版本号''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'reviewer_user_id'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN reviewer_user_id varchar(64) DEFAULT NULL COMMENT ''审核人用户ID''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'reviewer_name'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN reviewer_name varchar(100) DEFAULT NULL COMMENT ''审核人姓名快照''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'reviewed_at'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN reviewed_at datetime DEFAULT NULL COMMENT ''审核时间''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'review_comment'
);
SET @case_application_ddl = IF(@case_application_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN review_comment varchar(2000) DEFAULT NULL COMMENT ''审核意见，退回时必填''', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

SET @case_application_index_exists = (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND INDEX_NAME = 'idx_case_invoice_review'
);
SET @case_application_ddl = IF(@case_application_index_exists = 0,
    'ALTER TABLE case_invoice ADD INDEX idx_case_invoice_review (tenant_id,invoice_status,delete_flag,applied_at,reviewer_user_id)', 'SELECT 1');
PREPARE case_application_stmt FROM @case_application_ddl;
EXECUTE case_application_stmt;
DEALLOCATE PREPARE case_application_stmt;

ALTER TABLE case_invoice MODIFY COLUMN collection_method varchar(32) DEFAULT NULL COMMENT '取件方式：pickup-自取，courier-快递';
ALTER TABLE case_invoice MODIFY COLUMN invoice_status varchar(24) NOT NULL COMMENT '状态：draft-草稿，pending-待分配确认或财务审核，approved-历史审核通过待补录开票信息，rejected-分配异议或审核退回，issued-已审核并登记开票信息，voided-已作废';
ALTER TABLE case_letter MODIFY COLUMN letter_status varchar(24) NOT NULL COMMENT '状态：draft-草稿，pending-待风控审核，approved-审核通过，rejected-审核退回，issued-已出具，canceled-已取消';

