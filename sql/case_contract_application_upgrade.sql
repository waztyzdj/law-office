-- 合同获取申请记录；正式合同文件通过本案本人申请控制获取。
-- 依赖案件生命周期升级脚本及 case_contract、sys_file_relation 已建立。
CREATE TABLE IF NOT EXISTS case_contract_application
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    contract_id varchar(64) NOT NULL COMMENT '本案已审核正式合同ID',
    contract_type varchar(24) NOT NULL COMMENT '合同类型：formal-正式合同',
    template_name varchar(200) NOT NULL COMMENT '申请时合同名称快照',
    copies int NOT NULL COMMENT '申请获取份数',
    remark varchar(1000) DEFAULT NULL COMMENT '申请备注',
    delivery_method varchar(24) NOT NULL COMMENT '获取方式：pickup-自取，express-快递',
    pickup_location varchar(200) DEFAULT NULL COMMENT '自取地点快照',
    recipient_name varchar(100) DEFAULT NULL COMMENT '快递收件人',
    recipient_phone varchar(30) DEFAULT NULL COMMENT '快递联系电话',
    recipient_address varchar(500) DEFAULT NULL COMMENT '快递收件地址',
    applicant_user_id varchar(64) NOT NULL COMMENT '申请人用户ID',
    applicant_name varchar(100) DEFAULT NULL COMMENT '申请人姓名快照',
    applied_at datetime NOT NULL COMMENT '申请时间',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    KEY idx_case_contract_application_owner (tenant_id,case_id,applicant_user_id,delete_flag,applied_at),
    KEY idx_case_contract_application_contract (tenant_id,case_id,contract_id,delete_flag)
) ENGINE=InnoDB COMMENT='案件正式合同获取申请';
