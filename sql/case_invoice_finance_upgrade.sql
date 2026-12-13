-- 发票申请、收费关联及分配支付升级。
-- 在最新版 case_lifecycle_workbench_upgrade.sql、case_invoice_application_upgrade.sql
-- 及 sys_config_upgrade.sql 执行后运行。脚本可重复执行。
-- 预留款比例为0到1的小数，0.1表示10%；历史已审核分配保留原计提金额。

SET @invoice_receipt_ids_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'receipt_ids'
);
SET @invoice_receipt_ids_sql = IF(@invoice_receipt_ids_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN receipt_ids text DEFAULT NULL COMMENT ''申请选择的收费ID JSON数组，审核通过后关联收费流水'' AFTER paid_at',
    'SELECT 1');
PREPARE invoice_receipt_ids_stmt FROM @invoice_receipt_ids_sql;
EXECUTE invoice_receipt_ids_stmt;
DEALLOCATE PREPARE invoice_receipt_ids_stmt;

SET @invoice_retention_ratio_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'retention_ratio'
);
SET @invoice_retention_ratio_sql = IF(@invoice_retention_ratio_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN retention_ratio decimal(10,8) DEFAULT NULL COMMENT ''审核通过时租户预留款比例快照，0到1，历史记录可空'' AFTER allocation_mode',
    'SELECT 1');
PREPARE invoice_retention_ratio_stmt FROM @invoice_retention_ratio_sql;
EXECUTE invoice_retention_ratio_stmt;
DEALLOCATE PREPARE invoice_retention_ratio_stmt;

ALTER TABLE case_invoice_allocation
    MODIFY COLUMN reserve_payable decimal(15,2) NOT NULL DEFAULT 0 COMMENT '应付预留款（元），审核通过时应付总额乘租户预留款比例',
    MODIFY COLUMN consent_status varchar(20) NOT NULL DEFAULT 'pending' COMMENT '确认状态：pending、agreed、rejected，主办律师自动同意';

ALTER TABLE case_finance_transaction
    MODIFY COLUMN allocation_id varchar(64) DEFAULT NULL COMMENT '关联发票分配ID（普通分配款或预留款支付）',
    MODIFY COLUMN transaction_type varchar(32) NOT NULL COMMENT '类型：receipt-收费，refund-退费，invoice_void-退票，invoice_refund-退票退费，expense-费用支出，reserve_payment-预留款支付，allocation_payment-普通分配款支付';

-- 按申请时角色快照补齐主办律师的自动同意，历史其他人员确认继续有效。
UPDATE case_invoice_allocation a
JOIN case_invoice i ON i.id = a.invoice_id AND i.tenant_id = a.tenant_id AND i.case_id = a.case_id
SET a.consent_status = 'agreed', a.consent_at = COALESCE(a.consent_at, i.applied_at, NOW()),
    a.update_by = 'system', a.update_time = NOW()
WHERE a.delete_flag = 0 AND i.delete_flag = 0 AND i.invoice_status = 'pending'
  AND a.subject_type = 'lead_lawyer' AND a.consent_status = 'pending';

-- 待审核申请的预留款在财务通过时依据配置计算。
UPDATE case_invoice_allocation a
JOIN case_invoice i ON i.id = a.invoice_id AND i.tenant_id = a.tenant_id AND i.case_id = a.case_id
SET a.reserve_payable = 0
WHERE a.delete_flag = 0 AND i.delete_flag = 0 AND i.invoice_status = 'pending'
  AND i.retention_ratio IS NULL AND a.reserve_payable <> 0;
