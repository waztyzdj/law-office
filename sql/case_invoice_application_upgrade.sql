-- 案件发票申请字段和服务项目共用字典。
-- 请在 case_invoice、sys_dict、sys_dict_item、sys_tenant 已建立后执行。
-- 字典写入系统租户 0，并为当前未删除的所有租户分别补齐；新租户由默认字典同步逻辑继承。

-- 兼容最新版 lifecycle 已含发票资料字段的全新库，也可在旧库和重复部署时执行。
SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'party_id'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN party_id varchar(64) DEFAULT NULL COMMENT ''所选委托人ID''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'identity_number'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN identity_number varchar(128) DEFAULT NULL COMMENT ''开票证件号快照''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'general_taxpayer'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN general_taxpayer tinyint(1) DEFAULT NULL COMMENT ''是否一般纳税人：1是，0否''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'contact_address'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN contact_address varchar(200) DEFAULT NULL COMMENT ''发票联系地址''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'contact_phone'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN contact_phone varchar(45) DEFAULT NULL COMMENT ''发票联系电话''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'quantity'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN quantity int DEFAULT NULL COMMENT ''服务项目数量''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'unit'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN unit varchar(64) DEFAULT NULL COMMENT ''服务项目单位''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'specification'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN specification varchar(128) DEFAULT NULL COMMENT ''服务项目规格型号''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'paid'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN paid tinyint(1) DEFAULT NULL COMMENT ''是否已缴款：1是，0否''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'payer'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN payer varchar(100) DEFAULT NULL COMMENT ''付款人''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'paid_at'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN paid_at date DEFAULT NULL COMMENT ''付款日期''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'email'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN email varchar(100) DEFAULT NULL COMMENT ''电子邮箱''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'contract_id'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN contract_id varchar(64) DEFAULT NULL COMMENT ''关联合同ID''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'pickup_location'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN pickup_location varchar(200) DEFAULT NULL COMMENT ''自取地点''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'recipient_name'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN recipient_name varchar(100) DEFAULT NULL COMMENT ''快递收件人''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'recipient_phone'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN recipient_phone varchar(45) DEFAULT NULL COMMENT ''快递收件手机号''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'province'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN province varchar(64) DEFAULT NULL COMMENT ''快递省份''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'city'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN city varchar(64) DEFAULT NULL COMMENT ''快递城市''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'district'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN district varchar(64) DEFAULT NULL COMMENT ''快递区县''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'detail_address'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN detail_address varchar(255) DEFAULT NULL COMMENT ''快递详细地址''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'postal_code'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN postal_code varchar(20) DEFAULT NULL COMMENT ''邮政编码''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'finance_remark'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN finance_remark varchar(1000) DEFAULT NULL COMMENT ''财务附言''', 'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

SET @case_invoice_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'allocation_mode'
);
SET @case_invoice_column_ddl = IF(@case_invoice_column_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN allocation_mode varchar(16) DEFAULT NULL COMMENT ''申请时分配方式：ratio-比例，amount-金额''',
    'SELECT 1');
PREPARE case_invoice_column_stmt FROM @case_invoice_column_ddl;
EXECUTE case_invoice_column_stmt;
DEALLOCATE PREPARE case_invoice_column_stmt;

CREATE TABLE IF NOT EXISTS case_invoice_address
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    user_id varchar(64) NOT NULL COMMENT '所属用户ID',
    recipient_name varchar(100) NOT NULL COMMENT '收件人',
    recipient_phone varchar(45) NOT NULL COMMENT '收件手机号',
    province varchar(64) NOT NULL COMMENT '省份',
    city varchar(64) NOT NULL COMMENT '城市',
    district varchar(64) NOT NULL COMMENT '区县',
    detail_address varchar(255) NOT NULL COMMENT '详细地址',
    postal_code varchar(20) DEFAULT NULL COMMENT '邮政编码',
    default_flag tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否默认地址：1是，0否',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建时间',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    KEY idx_case_invoice_address_user (tenant_id,user_id,delete_flag,default_flag)
) ENGINE=InnoDB COMMENT='案件发票快递地址';

INSERT INTO sys_dict
    (id, dict_name, dict_code, description, delete_flag, tenant_id)
SELECT CONCAT('ci_srv_d_', MD5(tenant_list.tenant_id)), '发票服务项目', 'case_invoice_service_item',
       '案件发票申请服务项目', 0, tenant_list.tenant_id
FROM (
    SELECT '0' AS tenant_id
    UNION
    SELECT id FROM sys_tenant WHERE delete_flag = 0
) tenant_list
ON DUPLICATE KEY UPDATE
    dict_name = VALUES(dict_name), description = VALUES(description), delete_flag = 0;

INSERT INTO sys_dict_item
    (id, dict_id, item_text, item_value, description, sort_order, status, delete_flag, tenant_id)
SELECT CONCAT('ci_srv_i_', MD5(CONCAT(d.tenant_id, ':', item.item_value))), d.id,
       item.item_text, item.item_value, item.item_text, item.sort_order, 1, 0, d.tenant_id
FROM sys_dict d
JOIN (
    SELECT 1 AS sort_order, '律师费' AS item_text, '律师费' AS item_value UNION ALL
    SELECT 2, '代理费', '代理费' UNION ALL
    SELECT 3, '法律服务费', '法律服务费' UNION ALL
    SELECT 4, '咨询费', '咨询费' UNION ALL
    SELECT 5, '顾问费', '顾问费' UNION ALL
    SELECT 6, '法律顾问费', '法律顾问费' UNION ALL
    SELECT 7, '民事代理', '民事代理' UNION ALL
    SELECT 8, '民事诉讼', '民事诉讼' UNION ALL
    SELECT 9, '刑事代理', '刑事代理' UNION ALL
    SELECT 10, '刑事辩护', '刑事辩护' UNION ALL
    SELECT 11, '非诉', '非诉' UNION ALL
    SELECT 12, '代书费', '代书费' UNION ALL
    SELECT 13, '仲裁费', '仲裁费' UNION ALL
    SELECT 14, '商标费', '商标费' UNION ALL
    SELECT 15, '专利费', '专利费' UNION ALL
    SELECT 16, '其他', '其他'
) item
WHERE d.dict_code = 'case_invoice_service_item' AND d.delete_flag = 0
  AND (d.tenant_id = '0' OR EXISTS (
      SELECT 1 FROM sys_tenant t WHERE t.id = d.tenant_id AND t.delete_flag = 0
  ))
ON DUPLICATE KEY UPDATE
    dict_id = VALUES(dict_id), item_text = VALUES(item_text), item_value = VALUES(item_value),
    description = VALUES(description), sort_order = VALUES(sort_order), status = 1, delete_flag = 0;
