-- 案件函件类型字典初始化（MySQL 8）。
-- 前提：已执行 sql/建表脚本.sql，sys_tenant、sys_dict、sys_dict_item 已存在。
-- 范围：系统租户 0 + sys_tenant 中所有未删除租户（含停用租户）。
-- 默认租户 0 的字典供后续新租户通过现有默认数据同步逻辑继承。
-- 字典编码：case_letter_type；字典项值与显示文本相同，均不超过 case_letter.letter_type 的 32 字限制。
-- 按图片顺序维护 13 项；保留已有字典/字典项 ID，恢复同值已删除项并启用，保留其他自定义项。
-- 可在同一连接中整段重复执行；仅初始化字典，不修改历史函件申请，也不修改前后端代码。

SET NAMES utf8mb4;

DROP TEMPORARY TABLE IF EXISTS tmp_case_letter_type_items;
CREATE TEMPORARY TABLE tmp_case_letter_type_items (
    sort_order int NOT NULL,
    item_text varchar(64) NOT NULL,
    item_value varchar(32) NOT NULL,
    PRIMARY KEY (item_value)
) ENGINE=InnoDB;

INSERT INTO tmp_case_letter_type_items (sort_order, item_text, item_value)
VALUES
    (1, '委托书（担任申诉代理人）', '委托书（担任申诉代理人）'),
    (2, '委托书（担任辩护人）', '委托书（担任辩护人）'),
    (3, '委托书（担任诉讼代理人）', '委托书（担任诉讼代理人）'),
    (4, '律师调查专用介绍信', '律师调查专用介绍信'),
    (5, '律所介绍信', '律所介绍信'),
    (6, '重新鉴定、勘验申请书', '重新鉴定、勘验申请书'),
    (7, '会见函', '会见函'),
    (8, '律师事务所函(刑附民-诉讼代理人)', '律师事务所函(刑附民-诉讼代理人)'),
    (9, '律师事务所函(法院)', '律师事务所函(法院)'),
    (10, '接受指定辩护函', '接受指定辩护函'),
    (11, '申请会见函(国恐案)', '申请会见函(国恐案)'),
    (12, '律师事务所函(公安、检察院)', '律师事务所函(公安、检察院)'),
    (13, '其他', '其他');

DROP TEMPORARY TABLE IF EXISTS tmp_case_letter_type_tenants;
CREATE TEMPORARY TABLE tmp_case_letter_type_tenants (
    tenant_id varchar(64) NOT NULL,
    PRIMARY KEY (tenant_id)
) ENGINE=InnoDB;

INSERT INTO tmp_case_letter_type_tenants (tenant_id)
SELECT '0'
UNION
SELECT id FROM sys_tenant WHERE delete_flag = 0;

START TRANSACTION;

-- 主表通过既有 (tenant_id, dict_code) 唯一键复用已有 ID。
INSERT INTO sys_dict
    (id, dict_name, dict_code, description, create_by, create_time, delete_flag, tenant_id)
SELECT CONCAT('case_letter_type_d_', MD5(t.tenant_id)),
       '函件类型', 'case_letter_type', '案件函件申请类型',
       'system', NOW(), 0, t.tenant_id
FROM tmp_case_letter_type_tenants t
ON DUPLICATE KEY UPDATE
    dict_name = '函件类型',
    description = '案件函件申请类型',
    delete_flag = 0,
    delete_time = NULL,
    delete_by = NULL,
    update_by = 'system',
    update_time = NOW();

-- 明细没有 (tenant_id, dict_id, item_value) 唯一键，先按业务键更新，避免已有随机 ID 被重复插入。
UPDATE sys_dict_item i
JOIN sys_dict d ON d.id = i.dict_id AND d.tenant_id = i.tenant_id
JOIN tmp_case_letter_type_tenants t ON t.tenant_id = d.tenant_id
JOIN tmp_case_letter_type_items source_item ON source_item.item_value = i.item_value
SET i.item_text = source_item.item_text,
    i.description = source_item.item_text,
    i.sort_order = source_item.sort_order,
    i.status = 1,
    i.delete_flag = 0,
    i.delete_time = NULL,
    i.delete_by = NULL,
    i.update_by = 'system',
    i.update_time = NOW()
WHERE d.dict_code = 'case_letter_type' AND d.delete_flag = 0;

INSERT INTO sys_dict_item
    (id, dict_id, item_text, item_value, description, sort_order, status,
     create_by, create_time, delete_flag, tenant_id)
SELECT CONCAT('case_letter_type_i_', MD5(CONCAT(d.tenant_id, ':', source_item.item_value))),
       d.id, source_item.item_text, source_item.item_value, source_item.item_text,
       source_item.sort_order, 1, 'system', NOW(), 0, d.tenant_id
FROM sys_dict d
JOIN tmp_case_letter_type_tenants t ON t.tenant_id = d.tenant_id
CROSS JOIN tmp_case_letter_type_items source_item
WHERE d.dict_code = 'case_letter_type' AND d.delete_flag = 0
  AND NOT EXISTS (
      SELECT 1 FROM sys_dict_item existing_item
      WHERE existing_item.tenant_id = d.tenant_id AND existing_item.dict_id = d.id
        AND existing_item.item_value = source_item.item_value
  );

COMMIT;

-- 核对结果：每个目标租户 expected_item_count=13，enabled_item_count=13、matched_row_count=13。
-- 若 matched_row_count > 13，说明执行前已存在同值重复项，应在字典管理中另行核对。
SELECT t.tenant_id, d.id AS dict_id, d.dict_name, d.dict_code,
       13 AS expected_item_count,
       COUNT(DISTINCT CASE WHEN i.status = 1 AND i.delete_flag = 0 THEN source_item.item_value END) AS enabled_item_count,
       COUNT(i.id) AS matched_row_count
FROM tmp_case_letter_type_tenants t
LEFT JOIN sys_dict d ON d.tenant_id = t.tenant_id AND d.dict_code = 'case_letter_type' AND d.delete_flag = 0
CROSS JOIN tmp_case_letter_type_items source_item
LEFT JOIN sys_dict_item i ON i.dict_id = d.id AND i.tenant_id = t.tenant_id AND i.item_value = source_item.item_value
GROUP BY t.tenant_id, d.id, d.dict_name, d.dict_code
ORDER BY t.tenant_id;

DROP TEMPORARY TABLE tmp_case_letter_type_items;
DROP TEMPORARY TABLE tmp_case_letter_type_tenants;
