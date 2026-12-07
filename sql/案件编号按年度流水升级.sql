-- 已安装案件模块的业务库升级用。旧格式案件编号保持原值。
ALTER TABLE `case_number_sequence`
    MODIFY COLUMN `last_value` int NOT NULL DEFAULT '0' COMMENT '年度已分配的最大流水号',
    MODIFY COLUMN `case_date` date NOT NULL COMMENT '案件编号年份，固定存该年1月1日';

-- 旧版本按日记录的流水不属于新编号格式。年度序列以已存在的新格式案件号为准，包含逻辑删除案件。
UPDATE case_number_sequence sequence_row
LEFT JOIN (
    SELECT tenant_id, case_type,
           STR_TO_DATE(CONCAT(SUBSTRING(case_no, 2, 4), '-01-01'), '%Y-%m-%d') AS year_key,
           MAX(CAST(SUBSTRING_INDEX(SUBSTRING_INDEX(case_no, '号', 1), '第', -1) AS UNSIGNED)) AS max_value
    FROM case_record
    WHERE case_no REGEXP CONCAT(
              '^【[0-9]{4}】粤敬德',
              CASE case_type
                  WHEN 'criminal' THEN '刑'
                  WHEN 'civil' THEN '民'
                  WHEN 'administrative' THEN '行政'
                  WHEN 'arbitration' THEN '仲裁'
                  WHEN 'non_litigation' THEN '非诉'
                  WHEN 'legal_adviser' THEN '咨询'
                  WHEN 'bid_entry' THEN '投标入库'
              END,
              '字第[0-9]+号$'
          )
    GROUP BY tenant_id, case_type, year_key
) annual_cases
  ON annual_cases.tenant_id = sequence_row.tenant_id
 AND annual_cases.case_type = sequence_row.case_type
 AND annual_cases.year_key = sequence_row.case_date
SET sequence_row.last_value = COALESCE(annual_cases.max_value, 0)
WHERE sequence_row.case_date = STR_TO_DATE(
          CONCAT(YEAR(sequence_row.case_date), '-01-01'), '%Y-%m-%d'
      );

INSERT INTO case_number_sequence
    (id, tenant_id, case_type, case_date, `last_value`, create_time, update_time)
SELECT REPLACE(UUID(), '-', ''), tenant_id, case_type, year_key, max_value, NOW(), NOW()
FROM (
    SELECT tenant_id, case_type,
           STR_TO_DATE(CONCAT(SUBSTRING(case_no, 2, 4), '-01-01'), '%Y-%m-%d') AS year_key,
           MAX(CAST(SUBSTRING_INDEX(SUBSTRING_INDEX(case_no, '号', 1), '第', -1) AS UNSIGNED)) AS max_value
    FROM case_record
    WHERE case_no REGEXP CONCAT(
              '^【[0-9]{4}】粤敬德',
              CASE case_type
                  WHEN 'criminal' THEN '刑'
                  WHEN 'civil' THEN '民'
                  WHEN 'administrative' THEN '行政'
                  WHEN 'arbitration' THEN '仲裁'
                  WHEN 'non_litigation' THEN '非诉'
                  WHEN 'legal_adviser' THEN '咨询'
                  WHEN 'bid_entry' THEN '投标入库'
              END,
              '字第[0-9]+号$'
          )
    GROUP BY tenant_id, case_type, year_key
) annual_cases
ON DUPLICATE KEY UPDATE
    `last_value` = GREATEST(`last_value`, VALUES(`last_value`)),
    update_time = NOW();
