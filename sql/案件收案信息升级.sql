-- 已安装旧版案件模块的数据库执行一次：移除案件审批状态同步触发器并创建收案资料表。
-- 历史审批中心数据保留在原工作流表中；案件模块不再读取或写入这些数据。
DROP TRIGGER IF EXISTS `trg_case_workflow_status`;

ALTER TABLE `case_record`
    MODIFY COLUMN `case_status` varchar(20) NOT NULL DEFAULT 'draft' COMMENT '案件状态：draft-草稿，risk_review-待审核（审核逻辑后续实现），processing-办理中，closing-结案审核，archived-已归档，canceled-已取消',
    MODIFY COLUMN `current_process_instance_id` varchar(64) DEFAULT NULL COMMENT '历史审批中心实例关联字段，废弃且不参与案件权限或状态流转',
    MODIFY COLUMN `receive_date` date DEFAULT NULL COMMENT '收案日期，后续审核通过并进入办理中时记录';

CREATE TABLE IF NOT EXISTS `case_intake_info`
(
    `id` varchar(64) NOT NULL COMMENT '主键ID',
    `tenant_id` varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    `case_id` varchar(64) NOT NULL COMMENT '案件ID，关联案件主表',
    `litigation_stages_json` json NOT NULL COMMENT '委托阶段编码数组',
    `legal_aid` tinyint(1) DEFAULT NULL COMMENT '是否法律援助：1-是，0-否，NULL-未填写',
    `overseas_legal_service` tinyint(1) NOT NULL COMMENT '是否涉外法律服务：1-是，0-否',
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

CREATE TABLE IF NOT EXISTS `case_intake_client`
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

CREATE TABLE IF NOT EXISTS `case_intake_fee`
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
