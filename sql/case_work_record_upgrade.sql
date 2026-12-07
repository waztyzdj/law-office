-- 办案记录升级：仅新建独立业务表，不修改已有案件、附件、编号或成员数据。
-- 已有部署先执行基础文件表、案件模块及案件编号升级；本脚本可重复执行。
CREATE TABLE IF NOT EXISTS `case_work_record`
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

ALTER TABLE `sys_file_relation` MODIFY COLUMN `biz_purpose` varchar(32) DEFAULT NULL
    COMMENT '业务文件用途；case办案材料work_record；结案：closure_fee_receipt收费凭证、closure_main_material主要材料、closure_result_document结果文书、closure_report报告、closure_form呈批表、closure_other其他';
