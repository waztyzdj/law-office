-- 发票分配异议退回升级。
-- 先执行 case_lifecycle_workbench_upgrade.sql、case_invoice_application_upgrade.sql、
-- case_application_review_upgrade.sql 及站内消息建表脚本，再部署对应前后端。
-- 可重复执行，主办律师的调整待办由退回申请及当前分配实时派生。

ALTER TABLE case_invoice
    MODIFY COLUMN invoice_status varchar(24) NOT NULL COMMENT '状态：draft-草稿，pending-待分配确认或财务审核，approved-历史审核通过待补录开票信息，rejected-分配异议或审核退回，issued-已审核并登记开票信息，voided-已作废';

START TRANSACTION;

-- 兼容旧逻辑中已记录异议、仍停留在待确认的申请，使其进入主办调整入口。
UPDATE case_invoice i
SET i.invoice_status = 'rejected', i.revision = i.revision + 1,
    i.update_by = 'system', i.update_time = NOW()
WHERE i.delete_flag = 0 AND i.invoice_status = 'pending'
  AND EXISTS (
      SELECT 1 FROM case_invoice_allocation a
      WHERE a.tenant_id = i.tenant_id AND a.case_id = i.case_id AND a.invoice_id = i.id
        AND a.delete_flag = 0 AND a.consent_status = 'rejected'
  );

-- 关闭整轮全部分配确认消息，保留消息及已办理的历史记录。
UPDATE sys_message_action m
JOIN case_invoice_allocation a ON a.id = m.biz_id COLLATE utf8mb4_unicode_ci
  AND a.tenant_id = m.tenant_id COLLATE utf8mb4_unicode_ci AND a.delete_flag = 0
JOIN case_invoice i ON i.id = a.invoice_id AND i.tenant_id = a.tenant_id AND i.case_id = a.case_id
SET m.action_name = '查看分配', m.update_by = 'system', m.update_time = NOW()
WHERE m.delete_flag = 0 AND m.biz_type = 'case_invoice_allocation'
  AND m.action_name = '确认分配' AND i.delete_flag = 0 AND i.invoice_status = 'rejected';

UPDATE sys_message_action m
JOIN case_invoice i ON i.id = m.biz_id COLLATE utf8mb4_unicode_ci
  AND i.tenant_id = m.tenant_id COLLATE utf8mb4_unicode_ci
SET m.action_name = '查看详情', m.update_by = 'system', m.update_time = NOW()
WHERE m.delete_flag = 0 AND m.biz_type = 'case_invoice_application' AND m.action_name = '审核申请'
  AND i.delete_flag = 0 AND i.invoice_status = 'rejected';

COMMIT;
