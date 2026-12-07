-- 案件模块初始化脚本。先安装基础库（sys_files、sys_file_relation 等），再在同一数据库执行本脚本。
-- Case number: 【yyyy】粤敬德 + type label + 字第 + annual sequence + 号.
-- 兼容已有数据库：基础库中的文件用途字段仅在缺失时补充。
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

-- 编号类型字样：criminal=刑，civil=民，administrative=行政，arbitration=仲裁，
-- non_litigation=非诉，legal_adviser=咨询，bid_entry=投标入库。

CREATE TABLE `case_number_sequence`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL COMMENT '租户ID',
    `case_type` varchar(32) NOT NULL COMMENT '案件类型：criminal-刑事，civil-民事，administrative-行政，arbitration-仲裁，non_litigation-非诉，legal_adviser-法律顾问，bid_entry-投标入库',
    `case_date` date NOT NULL COMMENT '案件编号年份，固定存该年1月1日',
    `last_value` int NOT NULL DEFAULT '0' COMMENT '年度已分配的最大流水号',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime DEFAULT NULL COMMENT '创建日期',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime DEFAULT NULL COMMENT '更新日期',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_case_seq_tenant_type_date` (`tenant_id`,`case_type`,`case_date`)
) ENGINE = InnoDB COMMENT = '案件编号流水表';

-- 流水计数器不参与逻辑删除，避免删除案件或文件后复用已分配编号。
CREATE TABLE `case_serial_sequence`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL COMMENT '租户ID',
    `serial_month` date NOT NULL COMMENT '案件流水号月份，固定存当月1日，上海业务日期',
    `last_value` int NOT NULL DEFAULT 0 COMMENT '当月已分配的最大流水号，三位上限999',
    `create_time` datetime DEFAULT NULL COMMENT '创建时间',
    `update_time` datetime DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_case_serial_month` (`tenant_id`, `serial_month`)
) ENGINE = InnoDB COMMENT = '案件只读月度流水号计数器';

CREATE TABLE `case_file_number_sequence`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL COMMENT '租户ID',
    `case_id` varchar(64) NOT NULL COMMENT '案件ID',
    `file_prefix` varchar(2) NOT NULL COMMENT '文件编号前缀：HT合同、JA全部结案材料、FJ其他案件附件',
    `last_value` int NOT NULL DEFAULT 0 COMMENT '本案本前缀已分配的最大文件流水号，三位上限999',
    `create_time` datetime DEFAULT NULL COMMENT '创建时间',
    `update_time` datetime DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_case_file_number_prefix` (`tenant_id`, `case_id`, `file_prefix`)
) ENGINE = InnoDB COMMENT = '案件文件编号计数器';

CREATE TABLE `case_record`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `case_no` varchar(32) NOT NULL COMMENT '案件编号，租户内唯一',
    `case_serial_no` varchar(8) DEFAULT NULL COMMENT '只读流水号：N+两位年份+两位月份+三位序号，租户内按月跨类型递增',
    `case_title` varchar(200) NOT NULL COMMENT '案件名称',
    `revision` bigint NOT NULL DEFAULT 0 COMMENT '协同编辑版本号，每次修改递增',
    `case_type` varchar(32) NOT NULL COMMENT '案件类型：criminal-刑事，civil-民事，administrative-行政，arbitration-仲裁，non_litigation-非诉，legal_adviser-法律顾问，bid_entry-投标入库',
    `cause_id` varchar(64) DEFAULT NULL COMMENT '案由节点ID',
    `cause_name_snapshot` varchar(200) DEFAULT NULL COMMENT '案由名称快照',
    `cause_category_snapshot` varchar(32) DEFAULT NULL COMMENT '案由分类快照',
    `project_type_id` varchar(64) DEFAULT NULL COMMENT '非诉项目类型节点ID',
    `project_type_name_snapshot` varchar(200) DEFAULT NULL COMMENT '非诉项目类型名称快照',
    `project_name` varchar(30) DEFAULT NULL COMMENT '非诉和投标入库项目名称，最多30字',
    `bid_status` varchar(20) DEFAULT NULL COMMENT '竞标状态：won-已中标、bidding-竞标中、lost-未中标；NULL-未填写',
    `internal_project` tinyint(1) DEFAULT NULL COMMENT '是否内核项目，手工选择：1-是、0-否、NULL-未填写',
    `source_type` varchar(20) NOT NULL COMMENT '案源类型：personal-个人案源，public-公共案源',
    `source_depart_id` varchar(64) DEFAULT NULL COMMENT '案源提供部门ID',
    `source_depart_name` varchar(100) DEFAULT NULL COMMENT '案源提供部门名称快照',
    `market_depart_id` varchar(64) DEFAULT NULL COMMENT '合作市场部门ID',
    `market_depart_name` varchar(100) DEFAULT NULL COMMENT '合作市场部门名称快照',
    `criminal_type` varchar(40) DEFAULT NULL COMMENT '刑事类型编码，仅刑事案件填写',
    `case_status` varchar(40) NOT NULL DEFAULT 'draft' COMMENT '案件状态摘要：draft、risk_review、intake_rejected、intake_approved、contract_pending、contract_approved、contract_rejected、contract_changing、contract_terminating、contract_effective、contract_terminated、close_risk_pending、close_rejected、closed_unarchived、archived、canceled；processing/closing/close_finance_pending/archive_pending 为旧数据兼容状态',
    `current_stage` varchar(40) DEFAULT NULL COMMENT '当前流程阶段快照',
    `current_process_instance_id` varchar(64) DEFAULT NULL COMMENT '历史审批中心实例关联字段，废弃且不参与案件权限或状态流转',
    `receive_date` date DEFAULT NULL COMMENT '收案日期，后续审核通过并进入办理中时记录',
    `close_date` date DEFAULT NULL COMMENT '结案日期，风控结案审核通过时记录',
    `lawyer_insight` varchar(2000) DEFAULT NULL COMMENT '结案律师心得，选填，最多2000字',
    `remark` varchar(1000) DEFAULT NULL COMMENT '备注',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime DEFAULT NULL COMMENT '创建日期',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int NOT NULL DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by` varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_case_tenant_case_no` (`tenant_id`,`case_no`),
    UNIQUE KEY `uk_case_tenant_serial_no` (`tenant_id`,`case_serial_no`),
    KEY `idx_case_type_status` (`tenant_id`,`case_type`,`case_status`,`delete_flag`),
    KEY `idx_case_stage` (`tenant_id`,`current_stage`,`delete_flag`),
    KEY `idx_case_cause` (`tenant_id`,`cause_id`,`delete_flag`),
    KEY `idx_case_project_type` (`tenant_id`,`project_type_id`,`delete_flag`),
    KEY `idx_case_receive_date` (`tenant_id`,`receive_date`,`delete_flag`),
    KEY `idx_case_close_date` (`tenant_id`,`close_date`,`delete_flag`),
    KEY `idx_case_process_instance` (`tenant_id`,`current_process_instance_id`)
) ENGINE = InnoDB COMMENT = '案件主表';

CREATE TABLE `case_work_record`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `case_id` varchar(64) NOT NULL COMMENT '所属案件ID',
    `work_date` date NOT NULL COMMENT '工作日期，必填',
    `content` varchar(5000) NOT NULL COMMENT '工作内容，trim后必填，最多5000字',
    `creator_user_id` varchar(64) NOT NULL COMMENT '创建本人用户ID，由服务端记录，管理员不可代为修改删除',
    `creator_name` varchar(100) NOT NULL COMMENT '创建人姓名快照，由服务端记录',
    `file_relation_ids` json NOT NULL COMMENT '本条记录的sys_file_relation.id数组；关联为biz_type=case、biz_id=案件ID、biz_purpose=work_record',
    `revision` bigint NOT NULL DEFAULT 0 COMMENT '记录独立版本，每次编辑和删除递增，不修改案件版本',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建账号',
    `create_time` datetime DEFAULT NULL COMMENT '创建时间',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新账号',
    `update_time` datetime DEFAULT NULL COMMENT '更新时间',
    `delete_flag` int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by` varchar(64) DEFAULT NULL COMMENT '删除账号',
    PRIMARY KEY (`id`),
    KEY `idx_case_work_record_case_date` (`tenant_id`,`case_id`,`delete_flag`,`work_date`,`create_time`),
    KEY `idx_case_work_record_creator` (`tenant_id`,`creator_user_id`,`delete_flag`)
) ENGINE = InnoDB COMMENT = '案件办案记录；仅当前办理人新增，本人维护；材料复用系统文件及FJ编号';

CREATE TABLE `case_user_relation`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `case_id` varchar(64) NOT NULL COMMENT '案件ID',
    `user_id` varchar(64) NOT NULL COMMENT '用户ID',
    `username_snapshot` varchar(64) DEFAULT NULL COMMENT '用户账号快照',
    `user_name_snapshot` varchar(100) DEFAULT NULL COMMENT '用户姓名快照',
    `relation_type` varchar(32) NOT NULL COMMENT '人员角色：source_provider-案源提供人，lead_lawyer-主办律师，co_lawyer-协办律师，legal_assistant-律师助理，business_manager-业务员',
    `sort_order` int NOT NULL DEFAULT '0' COMMENT '排序',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime DEFAULT NULL COMMENT '创建日期',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int NOT NULL DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by` varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_case_user_relation_active` (`tenant_id`,`case_id`,`user_id`,`relation_type`,`delete_flag`),
    KEY `idx_case_user_case_type` (`tenant_id`,`case_id`,`relation_type`,`delete_flag`),
    KEY `idx_case_user_user_type` (`tenant_id`,`user_id`,`relation_type`,`delete_flag`,`case_id`)
) ENGINE = InnoDB COMMENT = '案件参与人员关系表';

CREATE TABLE `case_party`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `case_id` varchar(64) NOT NULL COMMENT '案件ID',
    `party_type` varchar(32) NOT NULL COMMENT '当事人类型：person-个人，company-企业，government-政府，social_org_other-社会组织及其他',
    `party_name` varchar(200) NOT NULL COMMENT '当事人姓名或组织名称',
    `id_type` varchar(32) DEFAULT NULL COMMENT '个人证件类型编码',
    `id_no` varchar(256) DEFAULT NULL COMMENT '个人证件号码',
    `unified_social_credit_code` varchar(64) DEFAULT NULL COMMENT '统一社会信用代码',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime DEFAULT NULL COMMENT '创建日期',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int NOT NULL DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by` varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`),
    KEY `idx_case_party_tenant_case` (`tenant_id`,`case_id`,`delete_flag`),
    KEY `idx_case_party_tenant_name` (`tenant_id`,`party_name`,`delete_flag`)
) ENGINE = InnoDB COMMENT = '案件当事人主体表';

CREATE TABLE `case_party_relation`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `case_id` varchar(64) NOT NULL COMMENT '案件ID',
    `party_id` varchar(64) NOT NULL COMMENT '当事人主体ID',
    `relation_type` varchar(32) NOT NULL COMMENT '当事人角色：entrusting-委托人，criminal_suspect-犯罪嫌疑人，relative_opponent-利益相对方，interested_party-利害关系人',
    `relation_name_snapshot` varchar(200) DEFAULT NULL COMMENT '当事人名称快照',
    `sort_order` int NOT NULL DEFAULT '0' COMMENT '排序',
    `remark` varchar(500) DEFAULT NULL COMMENT '备注',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime DEFAULT NULL COMMENT '创建日期',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int NOT NULL DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by` varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_case_party_relation_active` (`tenant_id`,`case_id`,`party_id`,`relation_type`,`delete_flag`),
    KEY `idx_case_party_relation_case_type` (`tenant_id`,`case_id`,`relation_type`,`delete_flag`),
    KEY `idx_case_party_relation_party` (`tenant_id`,`party_id`,`delete_flag`)
) ENGINE = InnoDB COMMENT = '案件当事人关系表';

CREATE TABLE `case_cause`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `parent_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '父节点ID，0表示根节点',
    `cause_code` varchar(64) NOT NULL COMMENT '节点编码',
    `cause_name` varchar(200) NOT NULL COMMENT '案由或非诉项目类型名称',
    `cause_category` varchar(32) NOT NULL COMMENT '树节点分类：criminal-刑事，civil-民事，administrative-行政，arbitration-仲裁，non_litigation_project-非诉项目类型',
    `level` int NOT NULL DEFAULT '1' COMMENT '树节点层级',
    `sort_order` int NOT NULL DEFAULT '0' COMMENT '排序',
    `status` varchar(20) NOT NULL DEFAULT 'enabled' COMMENT '启用状态：enabled-启用，disabled-停用',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime DEFAULT NULL COMMENT '创建日期',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int NOT NULL DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by` varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_case_cause_tenant_code` (`tenant_id`,`cause_code`),
    KEY `idx_case_cause_tenant_parent` (`tenant_id`,`parent_id`,`cause_category`,`status`,`delete_flag`,`sort_order`),
    KEY `idx_case_cause_tenant_category` (`tenant_id`,`cause_category`,`status`,`delete_flag`)
) ENGINE = InnoDB COMMENT = '案由与非诉项目类型树表';

CREATE TABLE `case_change_record`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `case_id` varchar(64) NOT NULL COMMENT '案件ID',
    `operation_type` varchar(32) NOT NULL COMMENT '变更操作类型编码',
    `before_snapshot_json` json DEFAULT NULL COMMENT '变更前数据快照',
    `after_snapshot_json` json DEFAULT NULL COMMENT '变更后数据快照',
    `operator_user_id` varchar(64) DEFAULT NULL COMMENT '操作人用户ID',
    `operator_name` varchar(100) DEFAULT NULL COMMENT '操作人姓名快照',
    `operate_time` datetime NOT NULL COMMENT '操作时间',
    `remark` varchar(1000) DEFAULT NULL COMMENT '备注',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime DEFAULT NULL COMMENT '创建日期',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int NOT NULL DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by` varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`),
    KEY `idx_case_change_tenant_case_time` (`tenant_id`,`case_id`,`delete_flag`,`operate_time`),
    KEY `idx_case_change_tenant_operator_time` (`tenant_id`,`operator_user_id`,`delete_flag`,`operate_time`)
) ENGINE = InnoDB COMMENT = '案件变更审计表';

CREATE TABLE `case_intake_info`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `case_id` varchar(64) NOT NULL COMMENT '案件ID，关联案件主表',
    `litigation_stages_json` json NOT NULL COMMENT '委托阶段编码数组',
    `legal_aid` tinyint(1) DEFAULT NULL COMMENT '是否法律援助：1-是，0-否，NULL-未填写',
    `overseas_legal_service` tinyint(1) NOT NULL COMMENT '是否涉外法律服务：1-是，0-否',
    `overseas_countries` varchar(500) DEFAULT NULL COMMENT '涉外国家或地区，选填文本，非涉外服务清空，支持模糊查询',
    `court_name` varchar(200) NOT NULL COMMENT '审理法院',
    `case_description` varchar(2000) NOT NULL COMMENT '案件陈述',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime DEFAULT NULL COMMENT '创建日期',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int NOT NULL DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by` varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_case_intake_info_case_active` (`tenant_id`,`case_id`,`delete_flag`),
    KEY `idx_case_intake_info_case` (`tenant_id`,`case_id`,`delete_flag`)
) ENGINE = InnoDB COMMENT = '案件收案信息表';

CREATE TABLE `case_intake_client`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `case_id` varchar(64) NOT NULL COMMENT '案件ID，关联案件主表',
    `client_party_id` varchar(64) NOT NULL COMMENT '客户对应的案件委托人主体ID',
    `client_name_snapshot` varchar(200) NOT NULL COMMENT '客户名称快照',
    `phone` varchar(40) NOT NULL COMMENT '联系电话',
    `email` varchar(254) DEFAULT NULL COMMENT '邮箱地址',
    `address` varchar(500) DEFAULT NULL COMMENT '联系地址',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime DEFAULT NULL COMMENT '创建日期',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int NOT NULL DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by` varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_case_intake_client_case_active` (`tenant_id`,`case_id`,`delete_flag`),
    KEY `idx_case_intake_client_party` (`tenant_id`,`client_party_id`)
) ENGINE = InnoDB COMMENT = '案件收案客户信息表';

CREATE TABLE `case_intake_fee`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `case_id` varchar(64) NOT NULL COMMENT '案件ID，关联案件主表',
    `fee_method` varchar(32) NOT NULL COMMENT '收费方式：one_time-一次性收费，annual-按年度收费，installment-分期收费，hourly-计时收费，per_item-计件收费，risk_agency-风险代理，semi_risk_agency-半风险代理，other-其他',
    `target_amount` decimal(15,2) NOT NULL COMMENT '标的金额（元）',
    `cumulative_receivable` decimal(15,2) NOT NULL COMMENT '累计应收金额（元）',
    `supplement` varchar(1000) DEFAULT NULL COMMENT '收费补充说明',
    `create_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime DEFAULT NULL COMMENT '创建日期',
    `update_by` varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int NOT NULL DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by` varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_case_intake_fee_case_active` (`tenant_id`,`case_id`,`delete_flag`),
    KEY `idx_case_intake_fee_case` (`tenant_id`,`case_id`,`delete_flag`)
) ENGINE = InnoDB COMMENT = '案件收案收费信息表';

-- Files: reuse sys_files + sys_file_relation with biz_type='case', biz_id=case_record.id.
-- Application constraints: atomic sequence allocation, no reuse after logical delete;
-- type locked after first draft save; public-source fields validated;
-- intake stores case, selected entrusting-party client, and fee details in dedicated tables;
-- intake submit atomically moves draft to risk_review (review actions are a later feature);
-- one lead_lawyer and one business_manager per case; tenant ownership checked across all IDs.
-- 案件菜单及权限由独立脚本「案件管理菜单.sql」「案件管理权限.sql」初始化。
