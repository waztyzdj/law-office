-- 案件详情工作台四阶段业务结构增量。
-- 依赖已安装案件模块及 case_record、case_change_record、sys_file_relation。
-- 本脚本仅补齐业务结构，不迁移历史审批中心数据；角色、人员、菜单和权限沿用系统现有配置。
SET @case_status_length = (
    SELECT CHARACTER_MAXIMUM_LENGTH
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'case_record'
      AND COLUMN_NAME = 'case_status'
);
SET @case_status_comment = (
    SELECT COLUMN_COMMENT
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'case_record'
      AND COLUMN_NAME = 'case_status'
);
SET @case_status_sql = IF(
    COALESCE(@case_status_length, 0) < 40 OR @case_status_comment <> '案件状态摘要：draft、risk_review、intake_rejected、intake_approved、contract_pending、contract_approved、contract_rejected、contract_changing、contract_terminating、contract_effective、contract_terminated、close_risk_pending、close_rejected、closed_unarchived、archived、canceled；processing/closing/close_finance_pending/archive_pending 为旧数据兼容状态',
    'ALTER TABLE case_record MODIFY COLUMN case_status varchar(40) NOT NULL DEFAULT ''draft'' COMMENT ''案件状态摘要：draft、risk_review、intake_rejected、intake_approved、contract_pending、contract_approved、contract_rejected、contract_changing、contract_terminating、contract_effective、contract_terminated、close_risk_pending、close_rejected、closed_unarchived、archived、canceled；processing/closing/close_finance_pending/archive_pending 为旧数据兼容状态''',
    'SELECT 1'
);
PREPARE case_status_stmt FROM @case_status_sql;
EXECUTE case_status_stmt;
DEALLOCATE PREPARE case_status_stmt;

ALTER TABLE case_record MODIFY COLUMN close_date date DEFAULT NULL COMMENT '结案日期，风控结案审核通过时记录';

CREATE TABLE IF NOT EXISTS case_stage_instance
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    stage_code varchar(20) NOT NULL COMMENT '阶段：intake-成案审核，contract-合同审核，closing-结案审核，archive-卷宗归档',
    attempt_no int NOT NULL COMMENT '该案件该阶段的尝试序号，从1递增',
    stage_status varchar(24) NOT NULL COMMENT '阶段状态：not_started、draft、pending、approved、rejected、withdrawn、canceled',
    submitter_user_id varchar(64) DEFAULT NULL COMMENT '提交人用户ID',
    submitter_name varchar(100) DEFAULT NULL COMMENT '提交人姓名快照',
    submitted_at datetime DEFAULT NULL COMMENT '提交时间',
    reviewer_user_id varchar(64) DEFAULT NULL COMMENT '审核人用户ID',
    reviewer_name varchar(100) DEFAULT NULL COMMENT '审核人姓名快照',
    reviewed_at datetime DEFAULT NULL COMMENT '审核时间',
    review_comment varchar(2000) DEFAULT NULL COMMENT '审核意见',
    withdrawn_by varchar(64) DEFAULT NULL COMMENT '撤销人用户ID',
    withdrawn_at datetime DEFAULT NULL COMMENT '撤销时间',
    revision bigint NOT NULL DEFAULT 0 COMMENT '并发版本号',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新日期',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    UNIQUE KEY uk_case_stage_attempt (tenant_id,case_id,stage_code,attempt_no,delete_flag),
    KEY idx_case_stage_current (tenant_id,case_id,stage_code,stage_status,delete_flag),
    KEY idx_case_stage_reviewer (tenant_id,reviewer_user_id,stage_status,submitted_at)
) ENGINE=InnoDB COMMENT='案件阶段提交与审核实例';

CREATE TABLE IF NOT EXISTS case_opinion
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    opinion_type varchar(20) NOT NULL COMMENT '意见类型：risk-风控意见，finance-财务意见',
    opinion varchar(2000) DEFAULT NULL COMMENT '审核意见',
    reviewer_user_id varchar(64) DEFAULT NULL COMMENT '填写人用户ID',
    reviewer_name varchar(100) DEFAULT NULL COMMENT '填写人姓名快照',
    reviewed_at datetime DEFAULT NULL COMMENT '填写时间',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    UNIQUE KEY uk_case_opinion_type (tenant_id,case_id,opinion_type,delete_flag),
    KEY idx_case_opinion_case (tenant_id,case_id,opinion_type,delete_flag)
) ENGINE=InnoDB COMMENT='案件风控及财务意见';

CREATE TABLE IF NOT EXISTS case_business_action
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    stage_instance_id varchar(64) DEFAULT NULL COMMENT '关联阶段实例ID；合同提交、正式上传和审核动作关联本轮合同阶段',
    stage_code varchar(20) NOT NULL COMMENT '动作所属阶段',
    action_code varchar(40) NOT NULL COMMENT '动作编码：intake_submit、intake_withdraw、intake_approve、intake_reject、risk_opinion_save、finance_opinion_save、contract_apply、contract_submit、contract_withdraw、contract_upload_formal、contract_approve、contract_reject、letter_apply、closure_submit、closure_approve、closure_reject、closure_withdraw、invoice_apply、invoice_approve、invoice_reject、receipt_record、archive_submit、case_export、case_cancel；contract_upload_preliminary、archive_approve 为历史动作',
    action_status varchar(20) NOT NULL COMMENT '动作状态：created、submitted、approved、rejected、withdrawn、completed、failed',
    related_type varchar(32) DEFAULT NULL COMMENT '关联业务类型：contract、letter、invoice、finance_transaction、closure_material',
    related_id varchar(64) DEFAULT NULL COMMENT '关联业务ID',
    idempotency_key varchar(100) DEFAULT NULL COMMENT '客户端或服务端幂等键',
    operator_user_id varchar(64) NOT NULL COMMENT '操作人用户ID',
    operator_name varchar(100) DEFAULT NULL COMMENT '操作人姓名快照',
    operated_at datetime NOT NULL COMMENT '操作时间',
    remark varchar(2000) DEFAULT NULL COMMENT '操作说明',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    UNIQUE KEY uk_case_action_idempotency (tenant_id,case_id,idempotency_key,delete_flag),
    KEY idx_case_action_timeline (tenant_id,case_id,operated_at,delete_flag),
    KEY idx_case_action_stage (tenant_id,case_id,stage_code,action_status,delete_flag),
    KEY idx_case_action_related (tenant_id,related_type,related_id,delete_flag)
) ENGINE=InnoDB COMMENT='案件阶段按钮操作与审计';

-- 兼容已执行过早期生命周期脚本的数据库，保留完整审核意见审计。
SET @case_action_remark_length = (
    SELECT CHARACTER_MAXIMUM_LENGTH
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'case_business_action'
      AND COLUMN_NAME = 'remark'
);
SET @case_action_remark_sql = IF(
    COALESCE(@case_action_remark_length, 0) < 2000,
    'ALTER TABLE case_business_action MODIFY COLUMN remark varchar(2000) DEFAULT NULL COMMENT ''操作说明''',
    'SELECT 1'
);
PREPARE case_action_remark_stmt FROM @case_action_remark_sql;
EXECUTE case_action_remark_stmt;
DEALLOCATE PREPARE case_action_remark_stmt;

CREATE TABLE IF NOT EXISTS case_contract
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    contract_no varchar(64) DEFAULT NULL COMMENT '合同编号',
    contract_name varchar(200) NOT NULL COMMENT '合同名称',
    contract_type varchar(24) NOT NULL COMMENT '合同类型：formal-正式合同，preliminary-历史预审合同',
    contract_status varchar(24) NOT NULL COMMENT '合同状态：draft-历史预审草稿，pending-本轮待审，rejected-本轮审核退回，approved、changing、terminating、effective、terminated',
    contract_version int NOT NULL DEFAULT 1 COMMENT '合同提交版本，对应阶段尝试序号；每轮仅一份有效正式合同，重传软删本轮旧正式记录',
    counterparty_name varchar(200) DEFAULT NULL COMMENT '相对方名称快照',
    applicant_user_id varchar(64) NOT NULL COMMENT '申请人用户ID',
    applicant_name varchar(100) DEFAULT NULL COMMENT '申请人姓名快照',
    applied_at datetime DEFAULT NULL COMMENT '申请时间',
    reviewed_at datetime DEFAULT NULL COMMENT '审核时间',
    review_user_id varchar(64) DEFAULT NULL COMMENT '审核人用户ID',
    review_comment varchar(2000) DEFAULT NULL COMMENT '审核意见',
    effective_at datetime DEFAULT NULL COMMENT '合同生效时间',
    terminated_at datetime DEFAULT NULL COMMENT '合同解除时间',
    termination_reason varchar(1000) DEFAULT NULL COMMENT '合同解除原因',
    file_relation_id varchar(64) DEFAULT NULL COMMENT '当前合同文件关系ID，文件实体仍在 sys_file_relation',
    required_flag tinyint NOT NULL DEFAULT 1 COMMENT '结案前是否必须完成：1-是，0-否；已退回历史轮次设为0，新轮次设为1',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新日期',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    UNIQUE KEY uk_case_contract_no (tenant_id,contract_no,delete_flag),
    KEY idx_case_contract_case_status (tenant_id,case_id,contract_status,delete_flag),
    KEY idx_case_contract_file (tenant_id,file_relation_id)
) ENGINE=InnoDB COMMENT='案件合同及生命周期';

CREATE TABLE IF NOT EXISTS case_contract_application
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    contract_id varchar(64) NOT NULL COMMENT '申请获取的已审核正式合同ID',
    contract_type varchar(24) NOT NULL COMMENT '合同类型：formal-正式合同',
    template_name varchar(200) NOT NULL COMMENT '申请时合同名称快照',
    copies int NOT NULL COMMENT '申请份数',
    remark varchar(1000) DEFAULT NULL COMMENT '申请备注',
    delivery_method varchar(24) NOT NULL COMMENT '取件方式：pickup-自取，express-快递',
    pickup_location varchar(500) DEFAULT NULL COMMENT '申请时自取地点快照',
    recipient_name varchar(100) DEFAULT NULL COMMENT '收件人姓名',
    recipient_phone varchar(30) DEFAULT NULL COMMENT '收件人联系电话',
    recipient_address varchar(500) DEFAULT NULL COMMENT '收件地址',
    applicant_user_id varchar(64) NOT NULL COMMENT '申请人用户ID',
    applicant_name varchar(100) DEFAULT NULL COMMENT '申请人姓名快照',
    applied_at datetime NOT NULL COMMENT '申请时间',
    application_status varchar(24) NOT NULL DEFAULT 'pending' COMMENT '申请状态：pending-待风控审核，approved-已通过，rejected-已退回；通过后方可下载',
    revision bigint NOT NULL DEFAULT 0 COMMENT '申请审核并发版本号',
    reviewer_user_id varchar(64) DEFAULT NULL COMMENT '审核人用户ID',
    reviewer_name varchar(100) DEFAULT NULL COMMENT '审核人姓名快照',
    reviewed_at datetime DEFAULT NULL COMMENT '审核时间',
    review_comment varchar(2000) DEFAULT NULL COMMENT '审核意见，退回时必填',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    KEY idx_case_contract_application_owner (tenant_id,case_id,applicant_user_id,delete_flag,applied_at),
    KEY idx_case_contract_application_contract (tenant_id,contract_id,delete_flag),
    KEY idx_case_contract_application_review (tenant_id,application_status,delete_flag,applied_at,reviewer_user_id)
) ENGINE=InnoDB COMMENT='案件已审核合同获取申请';

CREATE TABLE IF NOT EXISTS case_letter
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    letter_type varchar(32) NOT NULL COMMENT '函件类型编码',
    letter_title varchar(200) NOT NULL COMMENT '函件标题',
    recipient_name varchar(200) DEFAULT NULL COMMENT '收件方名称快照',
    client_name varchar(200) DEFAULT NULL COMMENT '函件内容：委托人',
    law_firm_name varchar(200) DEFAULT NULL COMMENT '函件内容：律所名称',
    lawyer_name varchar(200) DEFAULT NULL COMMENT '函件内容：律师姓名，多个姓名以顿号分隔',
    cause varchar(500) DEFAULT NULL COMMENT '函件内容：案由',
    appellant varchar(200) DEFAULT NULL COMMENT '函件内容：申诉人',
    defendant_name varchar(200) DEFAULT NULL COMMENT '函件内容：被告人、犯罪嫌疑人或上诉人',
    agency_item varchar(20) DEFAULT NULL COMMENT '函件内容：代理事项项次',
    agency_authority varchar(1000) DEFAULT NULL COMMENT '函件内容：代理权限',
    case_stage varchar(32) DEFAULT NULL COMMENT '函件内容：案件阶段编码，investigation/prosecution/first_instance/second_instance/protest/appeal/retrial/execution',
    recipient_organization varchar(200) DEFAULT NULL COMMENT '函件内容：收函单位，与快递收件人分别保存',
    investigation_matter varchar(1000) DEFAULT NULL COMMENT '函件内容：调查事项',
    issue_date date DEFAULT NULL COMMENT '函件内容：出函日期',
    valid_until date DEFAULT NULL COMMENT '函件内容：有效期截止日期',
    lawyer_phone varchar(30) DEFAULT NULL COMMENT '函件内容：律师电话',
    people_count varchar(10) DEFAULT NULL COMMENT '函件内容：人数，正整数',
    specific_matter varchar(1000) DEFAULT NULL COMMENT '函件内容：具体事宜',
    lawyer_contact varchar(500) DEFAULT NULL COMMENT '函件内容：律师通讯地址或联系方式',
    appraisal_matter varchar(1000) DEFAULT NULL COMMENT '函件内容：鉴定、勘验事项',
    existing_problem varchar(1000) DEFAULT NULL COMMENT '函件内容：存在的问题',
    meeting_location varchar(500) DEFAULT NULL COMMENT '函件内容：会见地点',
    party_name varchar(200) DEFAULT NULL COMMENT '函件内容：当事人',
    custom_content varchar(2000) DEFAULT NULL COMMENT '其他或自定义函件内容',
    copies int DEFAULT 1 COMMENT '函件份数，新申请为1至9999，历史记录默认1',
    delivery_method varchar(24) DEFAULT NULL COMMENT '取件方式：pickup-自取，express-快递；历史未录入时为空',
    pickup_location varchar(500) DEFAULT NULL COMMENT '申请时手动填写的自取地点快照',
    delivery_recipient_name varchar(100) DEFAULT NULL COMMENT '快递收件人姓名快照',
    delivery_recipient_phone varchar(30) DEFAULT NULL COMMENT '快递收件人联系电话快照',
    delivery_recipient_address varchar(500) DEFAULT NULL COMMENT '快递完整收件地址快照',
    letter_status varchar(24) NOT NULL COMMENT '状态：draft-草稿，pending-待风控审核，approved-审核通过，rejected-审核退回，issued-已出具，canceled-已取消',
    revision bigint NOT NULL DEFAULT 0 COMMENT '申请审核并发版本号',
    reviewer_user_id varchar(64) DEFAULT NULL COMMENT '审核人用户ID',
    reviewer_name varchar(100) DEFAULT NULL COMMENT '审核人姓名快照',
    reviewed_at datetime DEFAULT NULL COMMENT '审核时间',
    review_comment varchar(2000) DEFAULT NULL COMMENT '审核意见，退回时必填',
    applicant_user_id varchar(64) NOT NULL COMMENT '申请人用户ID',
    applicant_name varchar(100) DEFAULT NULL COMMENT '申请人姓名快照',
    applied_at datetime DEFAULT NULL COMMENT '申请时间',
    completed_at datetime DEFAULT NULL COMMENT '出具/完成时间',
    file_relation_id varchar(64) DEFAULT NULL COMMENT '函件文件关系ID',
    remark varchar(1000) DEFAULT NULL COMMENT '备注',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    KEY idx_case_letter_case_status (tenant_id,case_id,letter_status,delete_flag),
    KEY idx_case_letter_file (tenant_id,file_relation_id),
    KEY idx_case_letter_review (tenant_id,letter_status,delete_flag,applied_at,reviewer_user_id)
) ENGINE=InnoDB COMMENT='案件函件申请与出具';

CREATE TABLE IF NOT EXISTS case_finance_summary
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    fee_method varchar(32) DEFAULT NULL COMMENT '收费方式快照，来源收案收费信息',
    cumulative_receivable decimal(15,2) NOT NULL DEFAULT 0 COMMENT '累计应收金额（元）',
    cumulative_invoiced decimal(15,2) NOT NULL DEFAULT 0 COMMENT '累计开票金额（元）',
    cumulative_received decimal(15,2) NOT NULL DEFAULT 0 COMMENT '累计已收金额（元）',
    cumulative_refunded decimal(15,2) NOT NULL DEFAULT 0 COMMENT '累计已退金额（元）',
    actual_received decimal(15,2) NOT NULL DEFAULT 0 COMMENT '实际已收金额（元）',
    payable_reserve decimal(15,2) NOT NULL DEFAULT 0 COMMENT '应付预留款金额（元）',
    paid_reserve decimal(15,2) NOT NULL DEFAULT 0 COMMENT '已付预留款金额（元）',
    supplement varchar(1000) DEFAULT NULL COMMENT '收费补充说明快照',
    summary_version bigint NOT NULL DEFAULT 0 COMMENT '汇总版本号',
    calculated_at datetime DEFAULT NULL COMMENT '最近汇总时间',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    UNIQUE KEY uk_case_finance_summary_case (tenant_id,case_id,delete_flag),
    KEY idx_case_finance_summary_case (tenant_id,case_id,delete_flag)
) ENGINE=InnoDB COMMENT='案件财务详情汇总快照';

CREATE TABLE IF NOT EXISTS case_invoice
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    invoice_title varchar(200) NOT NULL COMMENT '发票抬头',
    invoice_number varchar(100) DEFAULT NULL COMMENT '发票号码',
    invoice_type varchar(32) NOT NULL COMMENT '发票类型编码',
    ticket_type varchar(32) DEFAULT NULL COMMENT '票据类型编码：personal-个人，company-单位',
    collection_method varchar(32) DEFAULT NULL COMMENT '取件方式：pickup-自取，courier-快递',
    service_item varchar(100) DEFAULT NULL COMMENT '服务项目',
    party_id varchar(64) DEFAULT NULL COMMENT '本案委托人ID',
    identity_number varchar(128) DEFAULT NULL COMMENT '申请时身份证号或税务登记号快照',
    general_taxpayer tinyint DEFAULT NULL COMMENT '是否一般纳税人：1-是，0-否',
    contact_address varchar(200) DEFAULT NULL COMMENT '联系地址',
    contact_phone varchar(45) DEFAULT NULL COMMENT '联系电话',
    quantity int DEFAULT NULL COMMENT '服务项目数量',
    unit varchar(64) DEFAULT NULL COMMENT '服务项目单位',
    specification varchar(128) DEFAULT NULL COMMENT '规格型号',
    paid tinyint DEFAULT NULL COMMENT '是否已缴款：1-是，0-否',
    payer varchar(100) DEFAULT NULL COMMENT '付款人',
    paid_at date DEFAULT NULL COMMENT '付款日期',
    receipt_ids text DEFAULT NULL COMMENT '申请选择的收费ID JSON数组，审核通过后关联收费流水',
    email varchar(100) DEFAULT NULL COMMENT '邮箱',
    contract_id varchar(64) DEFAULT NULL COMMENT '本案已审核正式合同ID',
    pickup_location varchar(200) DEFAULT NULL COMMENT '自取地点',
    recipient_name varchar(100) DEFAULT NULL COMMENT '收件人',
    recipient_phone varchar(45) DEFAULT NULL COMMENT '收件手机号',
    province varchar(64) DEFAULT NULL COMMENT '省份',
    city varchar(64) DEFAULT NULL COMMENT '城市',
    district varchar(64) DEFAULT NULL COMMENT '区县',
    detail_address varchar(255) DEFAULT NULL COMMENT '详细地址',
    postal_code varchar(20) DEFAULT NULL COMMENT '邮政编码',
    finance_remark varchar(1000) DEFAULT NULL COMMENT '申请人给财务的附言',
    invoice_status varchar(24) NOT NULL COMMENT '状态：draft-草稿，pending-待分配确认或财务审核，approved-历史审核通过待补录开票信息，rejected-分配异议或审核退回，issued-已审核并登记开票信息，voided-已作废',
    allocation_mode varchar(16) DEFAULT NULL COMMENT '申请时分配方式：ratio-比例，amount-金额',
    retention_ratio decimal(10,8) DEFAULT NULL COMMENT '审核通过时租户预留款比例快照，0到1，历史记录可空',
    revision bigint NOT NULL DEFAULT 0 COMMENT '申请审核并发版本号',
    reviewer_user_id varchar(64) DEFAULT NULL COMMENT '审核人用户ID',
    reviewer_name varchar(100) DEFAULT NULL COMMENT '审核人姓名快照',
    reviewed_at datetime DEFAULT NULL COMMENT '审核时间',
    review_comment varchar(2000) DEFAULT NULL COMMENT '审核意见，退回时必填',
    invoice_amount decimal(15,2) NOT NULL COMMENT '发票金额（元）',
    applied_at datetime DEFAULT NULL COMMENT '申请时间',
    issued_at datetime DEFAULT NULL COMMENT '开票时间',
    voided_at datetime DEFAULT NULL COMMENT '作废时间',
    applicant_user_id varchar(64) NOT NULL COMMENT '申请人用户ID',
    applicant_name varchar(100) DEFAULT NULL COMMENT '申请人姓名快照',
    file_relation_id varchar(64) DEFAULT NULL COMMENT '电子发票文件关系ID',
    remark varchar(1000) DEFAULT NULL COMMENT '备注',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    UNIQUE KEY uk_case_invoice_number (tenant_id,invoice_number,delete_flag),
    KEY idx_case_invoice_case_status (tenant_id,case_id,invoice_status,delete_flag),
    KEY idx_case_invoice_file (tenant_id,file_relation_id),
    KEY idx_case_invoice_review (tenant_id,invoice_status,delete_flag,applied_at,reviewer_user_id)
) ENGINE=InnoDB COMMENT='案件发票';

SET @case_invoice_allocation_mode_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice' AND COLUMN_NAME = 'allocation_mode'
);
SET @case_invoice_allocation_mode_sql = IF(@case_invoice_allocation_mode_exists = 0,
    'ALTER TABLE case_invoice ADD COLUMN allocation_mode varchar(16) DEFAULT NULL COMMENT ''申请时分配方式：ratio-比例，amount-金额'' AFTER invoice_status',
    'SELECT 1');
PREPARE case_invoice_allocation_mode_stmt FROM @case_invoice_allocation_mode_sql;
EXECUTE case_invoice_allocation_mode_stmt;
DEALLOCATE PREPARE case_invoice_allocation_mode_stmt;

CREATE TABLE IF NOT EXISTS case_invoice_allocation
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    invoice_id varchar(64) NOT NULL COMMENT '发票ID',
    subject_type varchar(24) NOT NULL COMMENT '分配主体类型：lead_lawyer、co_lawyer、legal_assistant、business_manager、other',
    subject_id varchar(64) DEFAULT NULL COMMENT '主体ID快照，可空表示外部主体',
    subject_name varchar(100) NOT NULL COMMENT '分配主体名称快照',
    allocation_ratio decimal(7,4) NOT NULL COMMENT '分配比例百分比，例如50.0000',
    allocation_amount decimal(15,2) NOT NULL COMMENT '分配金额（元）',
    payable_total decimal(15,2) NOT NULL DEFAULT 0 COMMENT '应付总额（元）',
    reserve_payable decimal(15,2) NOT NULL DEFAULT 0 COMMENT '应付预留款（元），审核通过时应付总额乘租户预留款比例',
    reserve_paid decimal(15,2) NOT NULL DEFAULT 0 COMMENT '已付预留款（元）',
    consent_status varchar(20) NOT NULL DEFAULT 'pending' COMMENT '确认状态：pending、agreed、rejected，主办律师自动同意',
    consent_comment varchar(1000) DEFAULT NULL COMMENT '分配主体拒绝意见',
    consent_at datetime DEFAULT NULL COMMENT '确认时间',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    KEY idx_case_invoice_allocation_invoice (tenant_id,invoice_id,delete_flag),
    KEY idx_case_invoice_allocation_case (tenant_id,case_id,delete_flag)
) ENGINE=InnoDB COMMENT='案件发票分配明细';

SET @case_invoice_allocation_consent_comment_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_invoice_allocation' AND COLUMN_NAME = 'consent_comment'
);
SET @case_invoice_allocation_consent_comment_sql = IF(@case_invoice_allocation_consent_comment_exists = 0,
    'ALTER TABLE case_invoice_allocation ADD COLUMN consent_comment varchar(1000) DEFAULT NULL COMMENT ''分配主体拒绝意见'' AFTER consent_status',
    'SELECT 1');
PREPARE case_invoice_allocation_consent_comment_stmt FROM @case_invoice_allocation_consent_comment_sql;
EXECUTE case_invoice_allocation_consent_comment_stmt;
DEALLOCATE PREPARE case_invoice_allocation_consent_comment_stmt;

CREATE TABLE IF NOT EXISTS case_invoice_address
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    user_id varchar(64) NOT NULL COMMENT '地址所属用户ID',
    recipient_name varchar(100) NOT NULL COMMENT '收件人',
    recipient_phone varchar(30) NOT NULL COMMENT '联系电话',
    province varchar(64) NOT NULL COMMENT '省份',
    city varchar(64) NOT NULL COMMENT '城市',
    district varchar(64) NOT NULL COMMENT '区县',
    detail_address varchar(255) NOT NULL COMMENT '详细地址',
    postal_code varchar(20) DEFAULT NULL COMMENT '邮政编码',
    default_flag tinyint NOT NULL DEFAULT 0 COMMENT '是否默认地址：1-是，0-否',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    KEY idx_case_invoice_address_user (tenant_id,user_id,delete_flag,default_flag,update_time)
) ENGINE=InnoDB COMMENT='案件发票、合同与函件共用的用户快递地址簿';

CREATE TABLE IF NOT EXISTS case_finance_transaction
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    invoice_id varchar(64) DEFAULT NULL COMMENT '关联发票ID',
    allocation_id varchar(64) DEFAULT NULL COMMENT '关联发票分配ID（普通分配款或预留款支付）',
    transaction_type varchar(32) NOT NULL COMMENT '类型：receipt-收费，refund-退费，invoice_void-退票，invoice_refund-退票退费，expense-费用支出，reserve_payment-预留款支付，allocation_payment-普通分配款支付',
    transaction_status varchar(24) NOT NULL COMMENT '流水状态快照：confirmed-财务已保存生效，pending/rejected 兼容历史审核记录',
    approval_status varchar(24) NOT NULL DEFAULT 'pending' COMMENT '历史审批状态兼容字段；新建收支明细保存为 approved',
    settlement_status varchar(24) NOT NULL DEFAULT 'pending' COMMENT '结算状态：新保存的收费、退款、退票及退票退费为 completed；pending/canceled 兼容历史记录',
    reviewer_user_id varchar(64) DEFAULT NULL COMMENT '历史财务审核人用户ID，新保存记录为空',
    reviewer_name varchar(100) DEFAULT NULL COMMENT '历史财务审核人姓名快照，新保存记录为空',
    reviewed_at datetime DEFAULT NULL COMMENT '历史财务审核时间，新保存记录为空',
    approval_reference varchar(100) DEFAULT NULL COMMENT '审批关联编号',
    refund_reason varchar(1000) DEFAULT NULL COMMENT '退款或退票原因',
    void_amount decimal(15,2) DEFAULT NULL COMMENT '发票作废金额（元）',
    reserve_amount decimal(15,2) DEFAULT NULL COMMENT '预留款金额（元）',
    review_comment varchar(2000) DEFAULT NULL COMMENT '审核意见',
    fee_type varchar(32) DEFAULT NULL COMMENT '收款费用类型：lawyer_fee-律师费',
    confirmed_by varchar(64) DEFAULT NULL COMMENT '确认收款的财务主管用户ID',
    confirmed_name varchar(100) DEFAULT NULL COMMENT '确认收款的财务主管姓名快照',
    confirmed_at datetime DEFAULT NULL COMMENT '财务主管确认时间',
    counterparty_name varchar(200) DEFAULT NULL COMMENT '付款/收款方名称快照；纯退票可为空',
    account_number_snapshot varchar(128) DEFAULT NULL COMMENT '银行账号快照，查询展示需脱敏',
    bank_name varchar(200) DEFAULT NULL COMMENT '开户行',
    amount decimal(15,2) NOT NULL COMMENT '交易金额（元，非负）',
    occurred_at datetime DEFAULT NULL COMMENT '到账/退款/支出时间',
    payment_method varchar(32) DEFAULT NULL COMMENT '支付方式编码',
    invoice_status varchar(24) DEFAULT NULL COMMENT '开票情况编码',
    reserve_flag tinyint NOT NULL DEFAULT 0 COMMENT '是否预留款：1-是，0-否',
    applicant_user_id varchar(64) NOT NULL COMMENT '经办人用户ID',
    applicant_name varchar(100) DEFAULT NULL COMMENT '经办人姓名快照',
    idempotency_key varchar(100) DEFAULT NULL COMMENT '财务操作幂等键',
    remark varchar(1000) DEFAULT NULL COMMENT '备注',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    UNIQUE KEY uk_case_finance_transaction_idempotency (tenant_id,case_id,idempotency_key,delete_flag),
    KEY idx_case_finance_transaction_case (tenant_id,case_id,transaction_type,transaction_status,delete_flag),
    KEY idx_case_finance_transaction_review (tenant_id,approval_status,delete_flag,create_time),
    KEY idx_case_finance_transaction_invoice (tenant_id,invoice_id,delete_flag),
    KEY idx_case_finance_transaction_allocation (tenant_id,allocation_id,delete_flag),
    KEY idx_case_finance_transaction_time (tenant_id,case_id,occurred_at,delete_flag)
) ENGINE=InnoDB COMMENT='案件收支及发票分配支付流水';

SET @case_finance_counterparty_required = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction'
      AND COLUMN_NAME = 'counterparty_name' AND IS_NULLABLE = 'NO'
);
SET @case_finance_counterparty_sql = IF(@case_finance_counterparty_required > 0,
    'ALTER TABLE case_finance_transaction MODIFY COLUMN counterparty_name varchar(200) DEFAULT NULL COMMENT ''付款/收款方名称快照；纯退票可为空''',
    'SELECT 1');
PREPARE case_finance_counterparty_stmt FROM @case_finance_counterparty_sql;
EXECUTE case_finance_counterparty_stmt;
DEALLOCATE PREPARE case_finance_counterparty_stmt;

-- 兼容已经创建过财务流水表的数据库，补齐交易详情、收款申请和确认人字段。
SET @case_finance_approval_reference_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'approval_reference'
);
SET @case_finance_approval_reference_sql = IF(@case_finance_approval_reference_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN approval_reference varchar(100) DEFAULT NULL COMMENT ''审批关联编号'' AFTER transaction_status',
    'SELECT 1');
PREPARE case_finance_approval_reference_stmt FROM @case_finance_approval_reference_sql;
EXECUTE case_finance_approval_reference_stmt;
DEALLOCATE PREPARE case_finance_approval_reference_stmt;

SET @case_finance_allocation_id_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'allocation_id'
);
SET @case_finance_allocation_id_sql = IF(@case_finance_allocation_id_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN allocation_id varchar(64) DEFAULT NULL COMMENT ''关联发票分配ID（预留款支付）'' AFTER invoice_id',
    'SELECT 1');
PREPARE case_finance_allocation_id_stmt FROM @case_finance_allocation_id_sql;
EXECUTE case_finance_allocation_id_stmt;
DEALLOCATE PREPARE case_finance_allocation_id_stmt;

-- 分离审核结果和实际收款/付款完成状态，兼容旧流水并保留原 transaction_status。
SET @case_finance_approval_status_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'approval_status'
);
SET @case_finance_approval_status_sql = IF(@case_finance_approval_status_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN approval_status varchar(24) NOT NULL DEFAULT ''pending'' COMMENT ''历史审批状态：pending-待审核，approved-通过，rejected-拒绝；新收支明细保存为approved'' AFTER transaction_status',
    'SELECT 1');
PREPARE case_finance_approval_status_stmt FROM @case_finance_approval_status_sql;
EXECUTE case_finance_approval_status_stmt;
DEALLOCATE PREPARE case_finance_approval_status_stmt;

SET @case_finance_settlement_status_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'settlement_status'
);
SET @case_finance_settlement_status_sql = IF(@case_finance_settlement_status_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN settlement_status varchar(24) NOT NULL DEFAULT ''pending'' COMMENT ''结算状态：新收支明细保存为completed；历史记录pending-待办理，completed-已完成，canceled-已取消'' AFTER approval_status',
    'SELECT 1');
PREPARE case_finance_settlement_status_stmt FROM @case_finance_settlement_status_sql;
EXECUTE case_finance_settlement_status_stmt;
DEALLOCATE PREPARE case_finance_settlement_status_stmt;

SET @case_finance_reviewer_user_id_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'reviewer_user_id'
);
SET @case_finance_reviewer_user_id_sql = IF(@case_finance_reviewer_user_id_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN reviewer_user_id varchar(64) DEFAULT NULL COMMENT ''财务主管审核人用户ID'' AFTER settlement_status',
    'SELECT 1');
PREPARE case_finance_reviewer_user_id_stmt FROM @case_finance_reviewer_user_id_sql;
EXECUTE case_finance_reviewer_user_id_stmt;
DEALLOCATE PREPARE case_finance_reviewer_user_id_stmt;

SET @case_finance_reviewer_name_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'reviewer_name'
);
SET @case_finance_reviewer_name_sql = IF(@case_finance_reviewer_name_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN reviewer_name varchar(100) DEFAULT NULL COMMENT ''财务主管审核人姓名快照'' AFTER reviewer_user_id',
    'SELECT 1');
PREPARE case_finance_reviewer_name_stmt FROM @case_finance_reviewer_name_sql;
EXECUTE case_finance_reviewer_name_stmt;
DEALLOCATE PREPARE case_finance_reviewer_name_stmt;

SET @case_finance_reviewed_at_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'reviewed_at'
);
SET @case_finance_reviewed_at_sql = IF(@case_finance_reviewed_at_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN reviewed_at datetime DEFAULT NULL COMMENT ''财务主管审核时间'' AFTER reviewer_name',
    'SELECT 1');
PREPARE case_finance_reviewed_at_stmt FROM @case_finance_reviewed_at_sql;
EXECUTE case_finance_reviewed_at_stmt;
DEALLOCATE PREPARE case_finance_reviewed_at_stmt;

SET @case_finance_review_index_exists = (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND INDEX_NAME = 'idx_case_finance_transaction_review'
);
SET @case_finance_review_index_sql = IF(@case_finance_review_index_exists = 0,
    'ALTER TABLE case_finance_transaction ADD INDEX idx_case_finance_transaction_review (tenant_id,approval_status,delete_flag,create_time)',
    'SELECT 1');
PREPARE case_finance_review_index_stmt FROM @case_finance_review_index_sql;
EXECUTE case_finance_review_index_stmt;
DEALLOCATE PREPARE case_finance_review_index_stmt;

SET @case_finance_allocation_index_exists = (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND INDEX_NAME = 'idx_case_finance_transaction_allocation'
);
SET @case_finance_allocation_index_sql = IF(@case_finance_allocation_index_exists = 0,
    'ALTER TABLE case_finance_transaction ADD INDEX idx_case_finance_transaction_allocation (tenant_id,allocation_id,delete_flag)',
    'SELECT 1');
PREPARE case_finance_allocation_index_stmt FROM @case_finance_allocation_index_sql;
EXECUTE case_finance_allocation_index_stmt;
DEALLOCATE PREPARE case_finance_allocation_index_stmt;

SET @case_finance_refund_reason_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'refund_reason'
);
SET @case_finance_refund_reason_sql = IF(@case_finance_refund_reason_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN refund_reason varchar(1000) DEFAULT NULL COMMENT ''退款或退票原因'' AFTER approval_reference',
    'SELECT 1');
PREPARE case_finance_refund_reason_stmt FROM @case_finance_refund_reason_sql;
EXECUTE case_finance_refund_reason_stmt;
DEALLOCATE PREPARE case_finance_refund_reason_stmt;

SET @case_finance_void_amount_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'void_amount'
);
SET @case_finance_void_amount_sql = IF(@case_finance_void_amount_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN void_amount decimal(15,2) DEFAULT NULL COMMENT ''发票作废金额（元）'' AFTER refund_reason',
    'SELECT 1');
PREPARE case_finance_void_amount_stmt FROM @case_finance_void_amount_sql;
EXECUTE case_finance_void_amount_stmt;
DEALLOCATE PREPARE case_finance_void_amount_stmt;

SET @case_finance_reserve_amount_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'reserve_amount'
);
SET @case_finance_reserve_amount_sql = IF(@case_finance_reserve_amount_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN reserve_amount decimal(15,2) DEFAULT NULL COMMENT ''预留款金额（元）'' AFTER void_amount',
    'SELECT 1');
PREPARE case_finance_reserve_amount_stmt FROM @case_finance_reserve_amount_sql;
EXECUTE case_finance_reserve_amount_stmt;
DEALLOCATE PREPARE case_finance_reserve_amount_stmt;

SET @case_finance_review_comment_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'review_comment'
);
SET @case_finance_review_comment_sql = IF(@case_finance_review_comment_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN review_comment varchar(2000) DEFAULT NULL COMMENT ''审核意见'' AFTER reserve_amount',
    'SELECT 1');
PREPARE case_finance_review_comment_stmt FROM @case_finance_review_comment_sql;
EXECUTE case_finance_review_comment_stmt;
DEALLOCATE PREPARE case_finance_review_comment_stmt;

SET @case_finance_fee_type_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'fee_type'
);
SET @case_finance_fee_type_sql = IF(@case_finance_fee_type_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN fee_type varchar(32) DEFAULT NULL COMMENT ''收款费用类型：lawyer_fee-律师费'' AFTER transaction_status',
    'SELECT 1');
PREPARE case_finance_fee_type_stmt FROM @case_finance_fee_type_sql;
EXECUTE case_finance_fee_type_stmt;
DEALLOCATE PREPARE case_finance_fee_type_stmt;

SET @case_finance_confirmed_by_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'confirmed_by'
);
SET @case_finance_confirmed_by_sql = IF(@case_finance_confirmed_by_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN confirmed_by varchar(64) DEFAULT NULL COMMENT ''确认收款的财务主管用户ID'' AFTER fee_type',
    'SELECT 1');
PREPARE case_finance_confirmed_by_stmt FROM @case_finance_confirmed_by_sql;
EXECUTE case_finance_confirmed_by_stmt;
DEALLOCATE PREPARE case_finance_confirmed_by_stmt;

SET @case_finance_confirmed_name_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'confirmed_name'
);
SET @case_finance_confirmed_name_sql = IF(@case_finance_confirmed_name_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN confirmed_name varchar(100) DEFAULT NULL COMMENT ''确认收款的财务主管姓名快照'' AFTER confirmed_by',
    'SELECT 1');
PREPARE case_finance_confirmed_name_stmt FROM @case_finance_confirmed_name_sql;
EXECUTE case_finance_confirmed_name_stmt;
DEALLOCATE PREPARE case_finance_confirmed_name_stmt;

SET @case_finance_confirmed_at_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'case_finance_transaction' AND COLUMN_NAME = 'confirmed_at'
);
SET @case_finance_confirmed_at_sql = IF(@case_finance_confirmed_at_exists = 0,
    'ALTER TABLE case_finance_transaction ADD COLUMN confirmed_at datetime DEFAULT NULL COMMENT ''财务主管确认时间'' AFTER confirmed_name',
    'SELECT 1');
PREPARE case_finance_confirmed_at_stmt FROM @case_finance_confirmed_at_sql;
EXECUTE case_finance_confirmed_at_stmt;
DEALLOCATE PREPARE case_finance_confirmed_at_stmt;

UPDATE case_finance_transaction
SET approval_status = CASE
        WHEN transaction_status = 'confirmed' THEN 'approved'
        WHEN transaction_status = 'rejected' THEN 'rejected'
        ELSE approval_status
    END,
    settlement_status = CASE
        WHEN transaction_status = 'confirmed' THEN 'completed'
        WHEN transaction_status = 'canceled' THEN 'canceled'
        ELSE settlement_status
    END,
    reviewer_user_id = COALESCE(reviewer_user_id, confirmed_by),
    reviewer_name = COALESCE(reviewer_name, confirmed_name),
    reviewed_at = COALESCE(reviewed_at, confirmed_at)
WHERE delete_flag = 0;

CREATE TABLE IF NOT EXISTS case_closure_material
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    stage_instance_id varchar(64) DEFAULT NULL COMMENT '结案/归档阶段实例ID',
    material_type varchar(32) NOT NULL COMMENT '材料类型：main_material、closure_report、closure_form、other',
    material_name varchar(200) NOT NULL COMMENT '材料名称',
    file_relation_id varchar(64) NOT NULL COMMENT '文件关系ID，文件实体仍在 sys_file_relation',
    required_flag tinyint NOT NULL DEFAULT 0 COMMENT '是否必需材料：1-是，0-否',
    material_status varchar(24) NOT NULL DEFAULT 'uploaded' COMMENT '状态：missing、uploaded、submitted、approved、rejected',
    uploaded_by varchar(64) DEFAULT NULL COMMENT '上传人用户ID',
    uploaded_at datetime DEFAULT NULL COMMENT '上传时间',
    review_comment varchar(1000) DEFAULT NULL COMMENT '审核意见',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    KEY idx_case_closure_material_case (tenant_id,case_id,material_type,delete_flag),
    KEY idx_case_closure_material_stage (tenant_id,stage_instance_id,delete_flag),
    KEY idx_case_closure_material_file (tenant_id,file_relation_id)
) ENGINE=InnoDB COMMENT='案件结案与归档材料关系';

CREATE TABLE IF NOT EXISTS case_close_application
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    stage_instance_id varchar(64) DEFAULT NULL COMMENT '结案审核阶段实例ID',
    application_no varchar(64) DEFAULT NULL COMMENT '结案申请编号',
    close_status varchar(24) NOT NULL COMMENT '状态：draft、risk_pending、rejected、closed_unarchived、withdrawn、canceled；finance_pending 为旧流程兼容状态，新审核通过后直接待归档',
    applicant_user_id varchar(64) NOT NULL COMMENT '申请人用户ID',
    applicant_name varchar(100) DEFAULT NULL COMMENT '申请人姓名快照',
    submitted_at datetime DEFAULT NULL COMMENT '提交时间',
    risk_reviewer_user_id varchar(64) DEFAULT NULL COMMENT '风控审核人用户ID',
    risk_reviewer_name varchar(100) DEFAULT NULL COMMENT '风控审核人姓名快照',
    risk_reviewed_at datetime DEFAULT NULL COMMENT '风控审核时间',
    risk_comment varchar(2000) DEFAULT NULL COMMENT '风控审核意见',
    finance_reviewer_user_id varchar(64) DEFAULT NULL COMMENT '财务审核人用户ID',
    finance_reviewer_name varchar(100) DEFAULT NULL COMMENT '财务审核人姓名快照',
    finance_reviewed_at datetime DEFAULT NULL COMMENT '财务审核时间',
    finance_comment varchar(2000) DEFAULT NULL COMMENT '财务审核意见',
    closed_at datetime DEFAULT NULL COMMENT '结案完成时间',
    revision bigint NOT NULL DEFAULT 0 COMMENT '并发版本号',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    UNIQUE KEY uk_case_close_application_no (tenant_id,application_no,delete_flag),
    KEY idx_case_close_application_case (tenant_id,case_id,close_status,delete_flag),
    KEY idx_case_close_application_stage (tenant_id,stage_instance_id,delete_flag)
) ENGINE=InnoDB COMMENT='案件结案申请及分段审核';

CREATE TABLE IF NOT EXISTS case_archive_record
(
    id varchar(64) NOT NULL COMMENT '主键ID',
    tenant_id varchar(64) NOT NULL DEFAULT '0' COMMENT '租户ID',
    case_id varchar(64) NOT NULL COMMENT '案件ID',
    stage_instance_id varchar(64) DEFAULT NULL COMMENT '卷宗归档阶段实例ID',
    archive_no varchar(64) DEFAULT NULL COMMENT '卷宗归档编号',
    archive_status varchar(24) NOT NULL COMMENT '状态：archived；pending、rejected、withdrawn 为旧审核流程兼容状态',
    submitter_user_id varchar(64) DEFAULT NULL COMMENT '提交人用户ID',
    submitter_name varchar(100) DEFAULT NULL COMMENT '提交人姓名快照',
    submitted_at datetime DEFAULT NULL COMMENT '提交时间',
    reviewer_user_id varchar(64) DEFAULT NULL COMMENT '审核人用户ID',
    reviewer_name varchar(100) DEFAULT NULL COMMENT '审核人姓名快照',
    reviewed_at datetime DEFAULT NULL COMMENT '审核时间',
    review_comment varchar(2000) DEFAULT NULL COMMENT '审核意见',
    archived_at datetime DEFAULT NULL COMMENT '归档完成时间',
    revision bigint NOT NULL DEFAULT 0 COMMENT '并发版本号',
    create_by varchar(64) DEFAULT NULL COMMENT '创建人',
    create_time datetime DEFAULT NULL COMMENT '创建日期',
    update_by varchar(64) DEFAULT NULL COMMENT '更新人',
    update_time datetime DEFAULT NULL COMMENT '更新时间',
    delete_flag int NOT NULL DEFAULT 0 COMMENT '删除标志：0-未删除，1-已删除',
    delete_time datetime DEFAULT NULL COMMENT '删除时间',
    delete_by varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (id),
    UNIQUE KEY uk_case_archive_no (tenant_id,archive_no,delete_flag),
    KEY idx_case_archive_case (tenant_id,case_id,archive_status,delete_flag),
    KEY idx_case_archive_stage (tenant_id,stage_instance_id,delete_flag)
) ENGINE=InnoDB COMMENT='案件卷宗归档记录';

