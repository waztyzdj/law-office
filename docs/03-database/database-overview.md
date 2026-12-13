# 数据库总体说明

数据库基础表脚本位于 `sql/建表脚本.sql`，案件模块使用独立脚本 `sql/案件模块建表脚本.sql`。

## 表清单

| 表名 | 说明 |
| --- | --- |
| `sys_category` | 通用类型。 |
| `sys_config` | 按租户隔离的系统配置项。 |
| `sys_depart` | 组织机构。 |
| `sys_depart_permission` | 部门权限关系。 |
| `sys_depart_role` | 部门角色。 |
| `sys_depart_role_permission` | 部门角色权限关系。 |
| `sys_depart_role_user` | 部门角色用户关系。 |
| `sys_dict` | 字典主表。 |
| `sys_dict_item` | 字典明细。 |
| `sys_files` | 文件元数据。 |
| `sys_file_acl` | 文件访问授权。 |
| `sys_file_relation` | 文件业务关联。 |
| `sys_permission` | 菜单和权限。 |
| `sys_role` | 角色。 |
| `sys_role_permission` | 角色权限关系。 |
| `sys_tenant` | 租户。 |
| `sys_user` | 用户。 |
| `sys_user_depart` | 用户部门关系。 |
| `sys_user_role` | 用户角色关系。 |
| `sys_user_tenant` | 用户租户关系。 |
| `sys_log` | 操作日志。 |
| `home_workbench_card` | 工作台卡片配置。 |
| `home_workbench_user_card` | 工作台用户卡片布局。 |
| `home_workbench_quick_entry` | 工作台快捷入口。 |
| `case_number_sequence` | 案件编号流水。 |
| `case_serial_sequence` | 租户每月跨案件类型的只读案件流水号计数器。 |
| `case_file_number_sequence` | 案件内按 HT/JA/FJ 前缀隔离的文件编号计数器。 |
| `case_record` | 案件主表。 |
| `case_user_relation` | 案件参与人员。 |
| `case_party` | 案件当事人主体。 |
| `case_party_relation` | 当事人与案件角色关系。 |
| `case_cause` | 案由与非诉项目类型树。 |
| `case_change_record` | 案件变更和状态审计。 |
| `case_work_record` | 办案记录、工作日期及内容、创建人和独立编辑版本；材料复用系统文件关联。 |
| `case_intake_info` | 案件收案信息。 |
| `case_intake_client` | 案件收案客户和联系方式。 |
| `case_intake_fee` | 案件收案收费信息。 |
| `case_opinion` | 案件最新风控及财务意见、填写人和填写时间。 |
| `case_contract_application` | 正式合同获取申请、取件快照和风控审核记录。 |
| `case_letter` | 共用的结构化函件内容、份数、取件快照、独立申请审核和出具信息。 |
| `case_invoice` | 发票申请、财务审核和开票信息。 |
| `case_invoice_address` | 当前租户内按用户隔离的合同、函件和发票共用收件地址簿。 |

## 通用字段

多数业务表包含：

- `id`
- `create_by`
- `create_time`
- `update_by`
- `update_time`
- `delete_flag`
- `tenant_id`

## 设计约定

- 默认使用逻辑删除。
- 多租户表通过 `tenant_id` 隔离。
- 用户、角色、权限等核心表建立必要唯一索引和查询索引。
- 字段变更时要同步 Entity、Req、VO、前端表单、接口文档和 SQL。
## 案件模块

案件模块不依赖审批中心工作流表。基础库和 `sql/站内消息建表脚本.sql` 就绪后执行案件脚本。已有旧版案件模块的数据库执行 [案件收案信息升级.sql](../../sql/案件收案信息升级.sql)，创建收案资料表并移除案件审批状态触发器。脚本也会在旧库缺少 `sys_file_relation.biz_purpose` 时补建该字段。案件按钮授权独立安装，见 [案件管理权限.sql](../../sql/案件管理权限.sql)。需求与行为见 [案件模块说明](../05-modules/case/README.md)，原始需求与字段设计见 [案件需求分析和数据库设计草案](../05-modules/case/案件模块需求分析与数据库设计草案.md)。

旧版案件库升级时，执行 [案件主表新增版本号.sql](../../sql/案件主表新增版本号.sql) 补充 `case_record.revision`。历史案件的初始版本为 0，重复执行会保留已有版本号。

案件编号改为按租户、案件类型和年份分配四位起步流水后，已有案件库执行 [案件编号按年度流水升级.sql](../../sql/案件编号按年度流水升级.sql)。旧格式案件编号保留，升级脚本按新格式已存在的案件编号重建年度流水。

案件只读流水号和文件编号上线前，停止案件写入并执行 [case_serial_file_number_upgrade.sql](../../sql/case_serial_file_number_upgrade.sql)。脚本新增 `case_record.case_serial_no`、`sys_file_relation.file_no`、唯一索引与两类永久计数器；历史补号包含软删记录，保留已有号，只提升高水位，支持重跑。月度或文件分组三位序号超过 999 时停止并回滚补号，先处理数据和编号容量后再上线。新建表脚本已包含同样结构；升级无需更名文件或改写原案件编号。

四阶段案件详情工作台升级执行 [case_lifecycle_workbench_upgrade.sql](../../sql/case_lifecycle_workbench_upgrade.sql)，新增阶段实例、意见、业务动作、合同、函件、财务、结案申请、结案材料和归档记录表。脚本只维护业务结构，角色、人员、菜单和权限沿用系统现有配置，不自动创建或补授权。状态映射和字段说明见[案件详情工作台与阶段流转设计](../05-modules/case/case-lifecycle-workbench-design.md)。

已部署案件工作台的旧库若出现财务流水缺少审核/结算状态、退款/作废/预留款详情、分配关联、发票分配方式或分配确认意见字段，需在后端当前连接的数据库中重新执行最新版 [case_lifecycle_workbench_upgrade.sql](../../sql/case_lifecycle_workbench_upgrade.sql)。脚本幂等补齐 `approval_status`、`settlement_status`、审核人和审核时间、`approval_reference`、`refund_reason`、`void_amount`、`reserve_amount`、`review_comment`、`allocation_id`、发票 `allocation_mode` 及分配确认意见，保留已有流水，并把原 `confirmed` 流水迁移为已审核且已完成。

案件发票申请上线前执行 [case_invoice_application_upgrade.sql](../../sql/case_invoice_application_upgrade.sql)，为发票申请增加资料及分配方式字段、建立用户快递地址簿，并为系统租户 0 和现有未删除租户补充服务项目字典；新租户通过既有默认字典同步继承。

函件类型字典执行 [案件函件类型字典初始化.sql](../../sql/案件函件类型字典初始化.sql)，字典编码为 `case_letter_type`。脚本按给定顺序为系统租户 `0` 和所有未删除租户（含停用租户）维护 13 项，字典值与中文显示文本一致；复用已有 ID，恢复并启用同值项，保留其他自定义项，可重复执行。后续新租户沿用默认租户字典同步。本脚本仅提供初始化 SQL，不修改历史函件申请。

结构化函件内容与取件资料上线前，已有库在申请审核升级后执行 [case_letter_content_upgrade.sql](../../sql/case_letter_content_upgrade.sql)。该脚本按缺失列补齐 `case_letter` 的 22 个共用内容字段、份数及自取/快递快照，可重复执行；不拆分函件类型表、不修改历史审核结果、不代填历史内容或取件方式。历史份数默认 1，其余新增字段允许为空。新库的生命周期 CREATE DDL 已含同样字段。函件使用合同与发票共用的当前用户地址簿，申请保存独立快递地址快照。

高级筛选上线前执行 [case_advanced_filter_upgrade.sql](../../sql/case_advanced_filter_upgrade.sql)，为案件补齐可空竞标状态及内核项目标记、为收案资料补齐涉外国家/地区，并扩展收费方式注释。新库建表脚本包含同样字段；历史未知值保留 NULL，不能作为“否”命中。日期、金额、人员和阶段均复用已有业务事实，不创建搜索专用影子数据。

合同获取、函件和发票申请审核上线前，在同一目标库已具备基础表、站内消息表、案件生命周期表及上述发票升级的前提下，执行 [case_application_review_upgrade.sql](../../sql/case_application_review_upgrade.sql)。该脚本按缺失结构为三类申请补齐审核状态、申请自身 `revision`、审核人/时间/意见及审核索引，可重复执行。既有合同获取申请默认 `pending`，须重新经风控审核通过才可下载，不自动批准。最新版生命周期 CREATE DDL 已包含审核结构；全新库仍按安装顺序执行发票升级及本脚本，补齐既有默认数据及统一检查。部署人员应在启用当前后端前核对实际连接库、备份和 DDL 结果，代码修改不代执行数据库。

申请审核直接以 `case_contract_application`、`case_letter`、`case_invoice` 的 `pending` 状态生成风控或财务共享待办，实际审核人的审核记录生成已办，不写入审批中心工作流表。正式合同内容读取要求当前用户本人已有 `approved` 获取申请。财务主管通过发票申请时在同一事务保存必需的发票号码、票据类型和开票时间，并将状态置为 `issued`；`approved` 仅为历史兼容状态，可补录开票信息。

发票分配有人拒绝时，申请进入 `rejected`，结束该发票全部分配确认及财务审核待办，由当前有效拒绝分配和主办律师关系生成调整待办。主办律师重提后原发票恢复 `pending`，旧分配软删留存，新分配重新确认，旧轮已确认记录保留本人已办。申请退回和重提均推进申请版本，沿用现有发票、分配及业务动作结构。

部署分配退回功能前，目标库先具备站内消息表，并完成生命周期、发票资料及申请审核升级，再执行 [case_invoice_allocation_return_upgrade.sql](../../sql/case_invoice_allocation_return_upgrade.sql)。该脚本同步 `invoice_status` 注释，将仍处于 `pending` 且当前有效分配存在拒绝结果的历史发票置为 `rejected` 并将版本加一，结束相关分配确认和申请消息动作。脚本可重复执行，主办律师调整待办由业务数据实时派生。

合同正式文件的本轮覆盖和审核退回复用已有合同、阶段、动作及文件关联结构，不增加表或字段。每轮只保留一份有效正式合同；覆盖解除旧文件关联并保留共享文件实体。退回使用现有 `rejected`、`contract_rejected` 状态及 `contract_reject` 动作，历史轮保留，重新提交另建审核尝试；字段使用说明见[表结构说明](tables.md)。

结案资料启用前，已有库执行 [case_closure_information_upgrade.sql](../../sql/case_closure_information_upgrade.sql)，按缺失列补齐可空的 `case_record.lawyer_insight varchar(2000)`；新库案件模块建表脚本已包含该字段。六类可选结案附件通过已有 `sys_file_relation.biz_purpose` 分类，无需新增文件表或迁移既有附件，正式合同沿用原合同关联与获取授权。

### 案由和项目类型租户数据

案由和非诉项目类型目录属于具体业务租户。既有数据从默认租户 0 迁至 `JINGDE` 时，先执行 [案件案由项目类型迁移至JINGDE租户.sql](../../sql/案件案由项目类型迁移至JINGDE租户.sql)，再执行 [案件案由初始化.sql](../../sql/案件案由初始化.sql)。迁移保留节点 ID 和树关系，并在存在活动案件引用或目标编码冲突时中止。

发票收费关联与分配支付上线时，先执行 `sql/sys_config_upgrade.sql`，再执行 `sql/case_invoice_finance_upgrade.sql`。后者幂等增加收费选择 receipt_ids 和审核比例快照 retention_ratio，补齐待审核发票主办律师自动同意，待审预留款改为通过审核时计提。普通分配付款复用财务流水 allocation_payment，预留付款沿用 reserve_payment。历史已审核分配保留原应付预留金额。
