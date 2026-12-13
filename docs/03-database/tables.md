# 表结构说明

本文件记录核心表的业务用途和重点字段。基础表完整字段以 `sql/建表脚本.sql` 为准，案件表完整字段以 `sql/案件模块建表脚本.sql` 为准；案件生命周期增量表以 `sql/case_lifecycle_workbench_upgrade.sql` 为准，既有申请表审核字段通过 `sql/case_application_review_upgrade.sql` 补齐。

## 案件流水号和文件编号

原 `case_record.case_no` 保留。新增 `case_serial_no varchar(8)` 保存只读 `NYYMM001` 月度流水号，并以 `(tenant_id,case_serial_no)` 建立唯一索引，不因逻辑删除复用。`case_serial_sequence` 以 `(tenant_id,serial_month)` 唯一，`serial_month` 为上海业务日期当月 1 日，`last_value` 保存跨案件类型的月度最大流水。

`sys_file_relation.file_no varchar(13)` 为案件文件关联的只读编号，非案件关联为空；唯一索引为 `(tenant_id,file_no)`，不含删除标记。格式为两位前缀 + 八位案件流水号 + 三位文件序号：`HT` 为全部合同、`JA` 为全部六类结案附件、`FJ` 为其他案件附件。`case_file_number_sequence` 以 `(tenant_id,case_id,file_prefix)` 唯一并保存 `last_value`，覆盖和移除不回退。两个序列表与原年度案号计数表一样属于永久计数器，不参与软删；取号在业务事务中原子递增，超过 999 拒绝并回滚。

新库字段和表位于基础及案件模块建表脚本。已有库在停止案件写入后执行 `sql/case_serial_file_number_upgrade.sql`：按创建时间、ID 稳定补齐空号，包含逻辑删除历史；保留已有号，只提高计数器高水位。案件创建时间为空时回退收案日期及上海当前月份。任一分组超过 999 时整批补号回滚，DDL 已完成部分仍保留，可处理后重跑。

## 案件办案记录

`case_work_record` 通过 `tenant_id/case_id` 归属案件。`work_date date` 和 `content varchar(5000)` 必填，`creator_user_id`、`creator_name` 为服务端保存的创建人 ID 与姓名快照，不能由客户端指定。记录带完整审计、逻辑删除字段及独立 `revision`；编辑或删除仅创建本人且仍为当前案件办理律师或律助时允许，不使用管理员豁免，不推进案件主表版本。

`file_relation_ids` 保存本条记录所拥有的 `sys_file_relation.id` JSON 数组，不重复存储文件元数据。附件固定 `biz_type=case`、`biz_id=案件ID`、`biz_purpose=work_record`，沿用 `FJ` 文件编号和案件文档访问权。更新只接受当前记录原有的有效关联，删除或移除时解除关联、保留共享文件实体和永久编号。普通案件附件接口不能上传或解绑该用途。

新库 DDL 包含在 `sql/案件模块建表脚本.sql`，已有库执行可重复运行的 [case_work_record_upgrade.sql](../../sql/case_work_record_upgrade.sql)。不需要新增菜单、角色或权限码，继续使用 `case:view/case:edit` 并叠加人员与创建人校验。

## 案件高级筛选字段

`case_record.bid_status varchar(20)` 记录手工选择的竞标状态：`won` 已中标、`bidding` 竞标中、`lost` 未中标；`internal_project tinyint(1)` 记录手工选择的是否内核项目。两个字段均允许 NULL 表示未填写，不从案件类型或审核状态推导。

`case_intake_info.overseas_countries varchar(500)` 保存涉外国家或地区选填文本，非涉外服务时清空。`case_intake_fee.fee_method` 白名单在原六项外增加 `risk_agency` 风险代理和 `semi_risk_agency` 半风险代理。现有库执行 `sql/case_advanced_filter_upgrade.sql` 幂等补列，不猜测历史值。

高级日期筛选复用真实业务时间，不增加冗余日期字段：首次收案为 `case_intake_info.create_time`；成案审核、结案提交/通过为最新对应 `case_stage_instance`；合同生效为正式合同的 `effective_at`。列表排序金额与财务详情一致，阶段与当事人摘要按页批量取数。

## 案件收案信息表

三张收案表各自通过 `tenant_id`、`case_id` 关联案件主表 `case_record`，同一案件每表仅一条有效资料；均包含审计和逻辑删除字段。

| 表 | 重点字段 | 业务用途 |
| --- | --- | --- |
| `case_intake_info` | `litigation_stages_json`、`legal_aid`、`overseas_legal_service`、`court_name`、`case_description` | 收案委托阶段与案件陈述。 |
| `case_intake_client` | `client_party_id`、`client_name_snapshot`、`phone`、`email`、`address` | 选定本案有效委托人，保存客户名称快照及联系方式。 |
| `case_intake_fee` | `fee_method`、`target_amount`、`cumulative_receivable`、`supplement` | 收费方式、标的与应收金额及补充说明；金额为非负的 `decimal(15,2)`。 |

收案保存将三组资料写入上列三表，案件仍为 `draft`。主办律师提交风控审核后，同一事务记录 `intake/approved` 和 `contract/pending` 两个阶段实例，案件更新为 `case_status=contract_pending`、`current_stage=contract`。风控主管的共享待办关联本轮合同阶段实例。

## 结案资料

`case_record.lawyer_insight varchar(2000)` 保存选填律师心得，允许为空。新库包含在案件模块建表脚本中，已有库执行 `sql/case_closure_information_upgrade.sql` 按缺失列补齐；保存时锁定案件并校验 `revision`。

六类选填附件继续使用 `sys_files`、`sys_file_relation`，固定 `biz_type=case`、`biz_id=案件ID`，按 `biz_purpose` 区分：`closure_fee_receipt`（收费凭证）、`closure_main_material`（案件主要材料）、`closure_result_document`（案件结果文书）、`closure_report`（结案报告）、`closure_form`（结案呈批表）、`closure_other`（其他结案文档）。不按文件名归类，也不重复写入预留的 `case_closure_material` 表。已有正式合同仍来自 `case_contract`，结案页只读引用，不重新上传或删除。

## `case_opinion`

案件详情页展示的风控意见和财务意见。每个案件每种意见保留一条有效记录，`opinion_type` 取 `risk`（风控）或 `finance`（财务），并保存 `opinion`、`reviewer_user_id`、`reviewer_name` 和 `reviewed_at`。姓名和时间由服务端按当前操作人生成。风控审核同时保留 `case_stage_instance.review_comment` 作为该次审核历史，详情栏目的风控意见保存最新意见。

该表包含租户、案件、审计和逻辑删除字段，由 `sql/case_lifecycle_workbench_upgrade.sql` 创建，可重复执行。

## 合同阶段已有表的使用

正式合同保存在 `case_contract` 中，`contract_type=formal`，`file_relation_id` 指向本案 PDF 文件关联，`contract_version` 为本轮合同阶段尝试序号。旧 `preliminary` 记录保留作历史数据。

风控主管上传正式合同后，`case_business_action.stage_instance_id`、`related_id` 将合同关联到本轮阶段。审核通过后，正式合同生效，合同阶段置为 `approved`，案件为 `contract_effective` 且 `current_stage=closing`。文件关联使用 `sys_file_relation`（`biz_type=case`、`biz_id=案件ID`、`biz_purpose=contract`）。

每轮仅保留一份有效正式合同，重传时仅软删本轮旧正式 `case_contract` 记录、解除其 `sys_file_relation`，保留共享文件实体和其他审核轮。退回复用 `rejected` 状态：当前阶段实例及本轮合同均标记为 `rejected`，案件为 `contract_rejected`、`current_stage=contract`，阶段记录保存审核人姓名、时间及退回原因，业务动作记录 `contract_reject`。本轮共享待办结束；主办律师重新提交后创建下一轮待审阶段，风控主管在新一轮上传正式合同，历史被退回轮保留，不覆盖或复用为新轮有效材料。上述约束由案件服务在锁定案件并核对 `revision` 后按阶段动作关联执行，不新增表、字段或授权。

合同退回时，本轮合同记录的 `required_flag` 设为 `0`，保留审核历史；下一轮新上传合同仍为 `1`，避免旧退回记录阻止后续结案。

## 合同获取申请与费用收取

`case_contract_application` 保存案件办理人员申请获取已审核正式合同的份数、取件方式、收件信息及申请人快照。`contract_id` 必须指向本案仍有效的已审核正式合同。`application_status` 为 `pending`（待风控审核）、`approved`（已通过）或 `rejected`（不通过）；仅当前用户本人 `approved` 获取申请允许下载，每次获取重新校验案件访问、合同状态及文件关联。案件附件和通用文件内容策略同样查询该审核事实。可见案件的申请列表用于记录查看，下载授权不扩散给其他查看人。该表由 `sql/case_lifecycle_workbench_upgrade.sql` 创建。

合同获取、函件和发票三类申请都保存自身并发版本 `revision bigint NOT NULL DEFAULT 0`，以及 `reviewer_user_id`、`reviewer_name`、`reviewed_at`、`review_comment varchar(2000)`。申请审核请求使用该版本，案件版本独立维护；不通过意见必填。审核人/时间/意见保存为历史快照，共享待办由申请状态查询，已办按实际审核人归属。三表分别建立包含租户、状态、逻辑删除标志、申请时间及审核人的审核索引。

## 案件函件申请

`case_letter` 保存 `letter_type`、`letter_title`、申请人/时间、函件内容、份数、取件资料及说明。12 种内置函件分为委托书（3）、介绍信（2）、办案函/申请书（7）三组，均复用该表；不按函件类型单独建表。接口将内容组织为 `content` 对象，数据库按以下字段平铺保存，仅使用当前类型适用字段。

| 内容字段 | 含义 |
| --- | --- |
| `client_name`、`law_firm_name`、`lawyer_name` | 委托人、律所、律师姓名快照，各 `varchar(200)`。 |
| `cause`、`appellant`、`defendant_name` | 案由 `varchar(500)`、申诉人 `varchar(200)`、被告人/犯罪嫌疑人/上诉人 `varchar(200)`。 |
| `agency_item`、`agency_authority`、`case_stage` | 代理事项项次 `varchar(20)`、代理权限 `varchar(1000)`、函件案件阶段 `varchar(32)`。阶段编码为 `investigation/prosecution/first_instance/second_instance/protest/appeal/retrial/execution`，对应侦查、审查起诉、一审、二审、抗诉阶段、申诉阶段、再审、执行；不混用案件生命周期阶段或收案委托阶段。 |
| `recipient_organization`、`investigation_matter` | 收函单位 `varchar(200)`、调查事项 `varchar(1000)`。旧 `recipient_name` 保留原收件方名称快照语义，兼容旧申请。 |
| `issue_date`、`valid_until`、`lawyer_phone` | 出函日期及有效期截止日期为 `date`，接口使用 `YYYY-MM-DD`；律师电话为 `varchar(30)`。 |
| `people_count`、`specific_matter`、`lawyer_contact` | 人数 `varchar(10)`（新申请校验正整数）、具体事宜 `varchar(1000)`、律师通讯地址或联系方式 `varchar(500)`。 |
| `appraisal_matter`、`existing_problem`、`meeting_location`、`party_name` | 鉴定/勘验事项、存在的问题均为 `varchar(1000)`，会见地点 `varchar(500)`，当事人 `varchar(200)`。 |
| `custom_content` | 其他或租户自定义类型函件的内容，`varchar(2000)`；这些类型另需填写 `letter_title` 函件名称，12 种内置类型由类型名称生成标题。 |

`copies` 为 1–9999 的函件份数，历史默认 1。`delivery_method` 使用与合同一致的 `pickup/express`；自取时手动填写 `pickup_location varchar(500)`，快递时保存 `delivery_recipient_name varchar(100)`、`delivery_recipient_phone varchar(30)`、`delivery_recipient_address varchar(500)`。快递收件人与内容中的收函单位分别保存。内容和取件新增列均允许空值，历史未录入的资料保持为空，不以案件现有值回填历史内容。已有库在申请审核升级后执行可重复运行的 [case_letter_content_upgrade.sql](../../sql/case_letter_content_upgrade.sql)，新库的生命周期 CREATE DDL 已含上述字段。

批量申请在一次事务中校验一次案件版本并保存多封，每封均为独立的 `case_letter` 记录，单独审核。提交后 `letter_status=pending`，当前租户风控主管审核后为 `approved/rejected`；既有 `draft/issued/canceled` 状态继续保留，审核通过不自动出具文件。审核字段和申请版本与合同获取共用约定，函件实际附件仍通过 `file_relation_id` 关联系统文件。

## 案件费用收取

`case_finance_transaction` 保存收费、退费、退票、退票退费及发票分配支付记录。`transaction_type` 区分 `receipt/refund/invoice_void/invoice_refund/reserve_payment/allocation_payment`；`approval_status` 记录 `pending/approved/rejected`，`settlement_status` 记录 `pending/completed/canceled`。审核人、审核时间、关联审批单、退款原因、作废金额、预留款金额和审核意见作为交易快照保存。`counterparty_name` 保存付款方或收款方快照，纯退票不涉及收付方时允许为空。`reserve_payment` 和 `allocation_payment` 通过 `allocation_id` 关联发票分配，只允许财务主管登记完成。前者 reserve_flag=1，后者为0，预留支付同步累计该分配 reserve_paid，已付总额包含两类已完成支付并兼容历史预留付款。收费审核通过并确认到账后计入已收；退款和退票退费须结算完成才计入已退；发票作废金额只冲减累计开票，不冲减实际已收。旧 `transaction_status` 和 `confirmed_*` 保留兼容，升级脚本把原 `confirmed` 记录迁移为已审核且已完成。

## 案件发票申请

`case_invoice` 保存发票抬头、金额、一般纳税人标记、服务项目、付款情况、关联合同和自取/快递信息。`allocation_mode` 保存申请时选择的 `ratio` 比例或 `amount` 金额分配方式。`paid_at` 为选填付款日期 date，接口使用 YYYY-MM-DD。receipt_ids 为申请选择的收费ID JSON数组，待审核申请会预占所选收费，审核通过才绑定 `case_finance_transaction.invoice_id`；审核拒绝后，收费根据 `invoice_status` 状态过滤重新开放。retention_ratio 为审核通过时的租户预留款比例快照，decimal(10,8)，范围0到1，历史已审核发票可为空。`identity_number` 是申请时的证件号快照，列表不返回该字段，记录详情仅向申请人本人或当前租户财务主管返回完整值。提交后 `invoice_status=pending`；财务主管审核通过时需同时填写发票号码、票据类型和开票时间，并在同一事务置为 `issued`，审核拒绝则置为 `rejected`。`issued` 计入累计开票金额；历史 `approved` 记录仍可补录开票信息。审核字段和申请版本与合同获取共用约定，发票号码租户内唯一。票据类型编码为 `personal` 或 `company`。服务项目配置在 `sys_dict`/`sys_dict_item`，字典编码为 `case_invoice_service_item`，系统租户 `0` 和已有未删除租户均有各自的字典记录。

`case_invoice_allocation` 为单张发票保存分配主体及姓名快照、比例、分配金额、应付总额、按审核时租户比例计算的应付预留、已付预留和确认状态。主办律师自动同意，其他分配人员分别确认。比例最多四位小数，金额精确到分；两种录入方式都保存派生字段，以最大分配项吸收舍入差来保证总额一致。`consent_comment` 保存分配主体拒绝意见。`case_lifecycle_workbench_upgrade.sql` 创建分配表并为既有表幂等补齐确认意见字段。

分配异议使 `case_invoice.invoice_status` 置为 `rejected` 并推进申请版本，当前有效分配中存在 `consent_status=rejected` 的记录用于识别分配退回。该发票的其他分配确认及财务审核待办随申请状态结束，主办律师收到 `invoice_allocation_adjustment` 调整待办。重提在案件锁和申请版本校验下重新校验 `receipt_ids` 的收费可用性，在同一事务软删旧轮分配、生成新 ID 的分配记录，将原发票恢复为 `pending` 并推进版本。新轮主办律师为 `agreed`，其他人员为 `pending`。旧轮分配的确认结果和拒绝意见继续保存，已确认记录仍可查询本人已办。

`case_invoice_address` 按租户和用户保存发票、合同获取和函件共用的快递地址、默认地址标记。三类申请均保存地址快照，后续修改地址簿不会改变既有申请记录。地址簿由 `sql/case_lifecycle_workbench_upgrade.sql` 创建。

已有案件库在基础表、消息表和生命周期表就绪后，先执行发票资料/地址簿/字典升级 `sql/case_invoice_application_upgrade.sql`，再执行可重复运行的 `sql/case_application_review_upgrade.sql`。后者按缺失列/索引补齐三类申请审核结构，既有合同获取申请默认进入 `pending`，须重新审核通过才可下载；当前后端启动并访问申请、待办前须完成 DDL。 随后执行 `sql/sys_config_upgrade.sql` 和 `sql/case_invoice_finance_upgrade.sql`，补齐租户配置比例、收费关联和付款流水类型。

## `sys_user`

用户表。

重点字段：

- `id`：用户 ID。
- `username`：登录账号，唯一。
- `realname`：真实姓名。
- `password`：BCrypt 密码摘要，接口默认不返回。
- `email`：邮箱，唯一。
- `phone`：手机号，唯一。
- `status`：用户状态。
- `work_no`：工号，唯一。
- `delete_flag`：逻辑删除标记。

## `sys_role`

角色表。

重点字段：

- `role_code`：角色编码，同一租户内唯一。
- `role_name`：角色名称。
- `description`：角色描述。

## `sys_permission`

菜单和权限表。

重点字段：

- `name`：菜单或权限名称。
- `perms`：权限码。
- `menu_type`：菜单类型，取值以建表脚本字段注释为准：`0` 一级菜单、`1` 子菜单、`2` 按钮权限。
- `parent_id`：父级菜单。
- `path`：前端路由路径。
- `component`：前端组件路径。
- `sort_no`：排序号。
- `status`：状态。
- `hidden`：是否隐藏。

## `sys_role_permission`

角色权限关系表。

重点字段：

- `role_id`
- `permission_id`
- `tenant_id`

## `sys_depart`

组织机构表。

重点字段：

- `parent_id`：父级机构。
- `depart_name`：机构名称。
- `org_code`：机构编码，唯一。
- `depart_order`：排序。

## `sys_user_depart`

用户部门关系表，也是审批中心组织关系解析的基础表。

重点字段：

- `user_id`：用户 ID。
- `dep_id`：部门 ID。
- `primary_depart_flag`：是否主部门，取值 `0` 否、`1` 是。
- `depart_leader_flag`：是否部门负责人，取值 `0` 否、`1` 是。
- `supervisor_user_id`：直属上级用户 ID，按当前部门维度维护。
- `tenant_id`：租户 ID。

关键索引：

- `idx_sud_tenant_user_primary`：按用户查询主部门。
- `idx_sud_tenant_dep_leader`：按部门解析唯一负责人。
- `idx_sud_tenant_supervisor`：按直属上级反查或校验组织关系。

## `sys_depart_role`

部门角色表，审批中心一期复用为部门岗位定义。

重点字段：

- `depart_id`：部门 ID。
- `role_name`：部门角色名称。
- `role_code`：部门角色编码。
- `workflow_enabled`：是否可作为审批岗位，取值 `0` 否、`1` 是。
- `tenant_id`：租户 ID。

## `sys_depart_role_user`

部门角色用户关系表，审批中心一期复用为部门岗位人员关系。

重点字段：

- `drole_id`：部门角色 ID。
- `user_id`：用户 ID。
- `tenant_id`：租户 ID。

## `sys_tenant`

租户表。

重点字段：

- `name`：租户名称。
- `status`：租户状态。
- `begin_date`、`end_date`：租户有效期。

## `sys_dict` / `sys_dict_item`

字典主表和字典明细。

重点字段：

- `dict_code`：字典编码，同一租户内唯一。
- `item_text`：字典项文本。
- `item_value`：字典项值。
- `sort_order`：排序。
- `status`：状态。

## `sys_config`

按租户保存配置项编码、名称和值，唯一键为 `(tenant_id, config_code)`。默认租户 `0` 的配置作为新租户初始化模板，复制时不覆盖租户已有配置。`RetentionRatio` 为预留款比例，配置值使用 0 至 1 的小数，例如 `0.1` 表示 10%，最多 8 位小数，缺失时业务读取默认值 `0`。历史数据库执行 `sql/sys_config_upgrade.sql`，脚本会为当前所有未删除租户和默认租户补入缺失的 `RetentionRatio=0` 配置并初始化配置项菜单和权限。

## `sys_files`

文件元数据表。

重点字段：

- `file_name`
- `url`
- `file_size`
- `file_type`
- `store_type`：文件上传或虚拟整理类型，文档中心使用 `shared_view` 表示“共享给我”个人整理文件夹，`shared_by_me` 表示“我的共享”整理文件夹，`business_module_view` 和 `business_record_view` 表示业务文档接口返回的虚拟业务模块/业务数据目录；历史数据中可能存在的 `business_view` 表示旧版“业务文档”个人整理文件夹，仅兼容只读展示。
- `parent_id`
- `tenant_id`
- `iz_folder`
- `iz_star`：是否收藏，取值 `1` 是、`0` 否。
- `star_time`：收藏时间，用于文档中心和工作台“我的收藏”按收藏时间倒序展示；历史收藏可由迁移脚本回填更新时间或创建时间。
- `share_perms`
- `enable_down`
- `enable_updat`
- 关键索引：`idx_sf_tenant_parent_active_folder_time` 支撑文档中心按目录加载子级、左侧树只加载文件夹和列表默认排序；`idx_sf_tenant_owner_active_parent` 支撑本人目录、回收站和按所有者确认文件归属；`idx_sf_tenant_owner_store_parent_active` 支撑共享给我、我的共享、业务文档等个人整理文件夹查询；`idx_sf_tenant_owner_star_time` 支撑当前用户收藏列表按收藏时间查询。

## `sys_file_version`

文件历史版本表，用于保存 ONLYOFFICE 在线编辑产生的不可变历史快照。

重点字段：

- `file_id`：文件 ID。
- `version_no`：同一文件内递增版本号。
- `version_type`：版本类型，`upload` 表示上传初始版本，`final` 表示 ONLYOFFICE 最终保存，`restore` 表示从历史版本恢复生成。
- `object_name`：历史版本在 MinIO 中的不可变对象名。
- `changes_object_name`：ONLYOFFICE 变更包对象名，预留原生历史回放。
- `checksum`：内容 SHA-256 校验值，用于跳过未变化的最终保存。
- `history_json`：ONLYOFFICE 回调中的 `history` 原文，预留后续历史回放。
- `editor_id` / `editor_name`：编辑用户 ID 和姓名。
- `tenant_id`：租户 ID。

## `sys_file_acl`

文件访问授权表，用于文档中心共享给当前租户、当前租户内用户、部门或角色。

重点字段：

- `file_id`：文件 ID。
- `target_type`：授权目标类型，取值 `user`、`depart`、`role`、`tenant`。
- `target_id`：授权目标 ID；`target_type=tenant` 时使用当前租户 ID。
- `permission`：授权权限，取值 `read`、`download`、`update`、`manage`。
- `expire_time`：授权过期时间。
- `tenant_id`：租户 ID。
- 关键索引：`idx_sfa_tenant_target` 支撑共享给我、租户共享、部门共享等按授权目标查询；`idx_sfa_tenant_file` 支撑按文件批量判断是否已共享；`idx_sfa_tenant_creator_active_file` 支撑我的共享按创建人查询共享记录。

## `sys_file_relation`

文件业务关联表，用于业务模块附件绑定，也复用为文档中心个人归类关系。

重点字段：

- `file_id`：文件 ID。
- `biz_type`：业务类型；审批中心附件使用 `workflow_approval`；文档中心内部使用 `document_shared:<userId>` 记录“共享给我”个人归类；历史数据中可能存在 `document_business:<userId>` 业务文档个人归类，仅兼容只读展示。
- `file_no`：案件域生成的只读文件编号，HT/JA/FJ + 案件流水号 + 三位文件流水；其他业务关联为空，通用上传、绑定请求不接受客户端指定该字段。
- `biz_id`：业务数据 ID；文档中心个人归类场景下为目标整理文件夹 ID。
- `relation_type`：关系类型，`1` 表示业务附件，`2` 表示“共享给我”个人整理；历史数据中可能存在 `3` 表示旧版“业务文档”个人整理。
- `tenant_id`：租户 ID。

## 工作台表

以下为工作台一期新增表。工作台业务表统一使用 `home_workbench_*` 前缀，用于保存首页卡片配置、用户个性化布局和快捷入口。工作台只保存通用首页展示配置，不复制审批、消息、文档等业务模块的核心数据。完整字段和索引以 `sql/建表脚本.sql` 为准。

### `home_workbench_card`

工作台卡片配置表，由系统管理员维护系统允许展示的卡片、默认布局和卡片权限。

重点字段：

- `card_code`：卡片编码，同一租户有效数据内唯一，例如 `todo`、`cc`、`quick-entry`、`message`、`favorite`、`metrics`。
- `card_name`：卡片名称。
- `component_key`：前端预置卡片组件标识，只能从组件注册表选择。
- `permission_code`：卡片权限码，可为空；为空时拥有工作台访问权的用户默认可见。
- `status`：状态，取值 `enabled`、`disabled`。
- `default_visible`：默认是否展示，取值 `0` 否、`1` 是。
- `default_sort`：默认排序。
- `default_size`：默认尺寸，取值 `small`、`medium`、`large`、`full`。
- `default_refresh_interval`：默认刷新间隔，单位秒。
- `config_json`：卡片扩展配置 JSON，只保存展示参数，不保存脚本、SQL 或任意组件路径。
- `remark`：备注。
- `tenant_id`：租户 ID。

关键索引：

- `uk_home_wc_tenant_code_active(tenant_id, card_code, delete_flag)`：同租户有效卡片编码唯一。
- `idx_home_wc_tenant_status_sort(tenant_id, status, delete_flag, default_sort)`：查询启用卡片和默认排序。
- `idx_home_wc_component_key(component_key)`：按组件标识排查配置。

### `home_workbench_user_card`

工作台用户卡片布局表，用于保存当前用户在当前租户下的卡片显隐、尺寸和栅格位置。

重点字段：

- `user_id`：用户 ID。
- `card_code`：卡片编码，对应 `home_workbench_card.card_code`。
- `visible`：当前用户是否显示，取值 `0` 否、`1` 是。
- `sort_no`：当前用户内部排序，由服务端根据栅格位置派生，用于兼容旧布局和无坐标兜底。
- `size`：当前用户尺寸，取值 `small`、`medium`、`large`、`full`。
- `grid_x` / `grid_y`：当前用户栅格横向、纵向位置，从 `0` 开始。
- `grid_w` / `grid_h`：当前用户栅格宽度和高度；宽度按 12 列栅格计，高度按工作台行高单位计。
- `config_json`：预留用户级扩展配置 JSON；一期不用于列表每页行数，卡片展示行数以 `home_workbench_card.config_json` 为准。
- `tenant_id`：租户 ID。

关键索引：

- `uk_home_wuc_tenant_user_card_active(tenant_id, user_id, card_code, delete_flag)`：同一用户同一卡片只保留一条有效个性化记录。
- `idx_home_wuc_tenant_user_sort(tenant_id, user_id, delete_flag, sort_no)`：兼容无坐标布局和默认顺序兜底。
- `idx_home_wuc_tenant_user_grid(tenant_id, user_id, delete_flag, grid_y, grid_x)`：按栅格位置查询当前用户布局。

### `home_workbench_quick_entry`

工作台快捷入口表，用于保存系统默认快捷入口和用户个人快捷入口。

重点字段：

- `owner_type`：归属类型，取值 `system`、`user`；`system` 表示管理员配置的系统默认入口，`user` 表示用户个人入口。
- `owner_user_id`：归属用户 ID；`owner_type=user` 时保存当前用户 ID，`owner_type=system` 时固定保存 `system`，避免唯一索引受 `NULL` 语义影响。
- `entry_code`：入口编码，同一租户、同一归属范围有效数据内唯一。
- `entry_name`：入口名称。
- `entry_type`：入口类型，取值 `menu`、`link`。
- `menu_id`：菜单 ID，入口指向系统菜单时对应 `sys_permission.id`。
- `path`：内部菜单路由或外部链接地址。
- `permission_code`：入口权限码，可为空；不为空时必须校验当前用户权限。
- `icon`：入口图标。
- `sort_no`：排序。
- `status`：状态，取值 `enabled`、`disabled`。
- `config_json`：扩展配置 JSON。
- `tenant_id`：租户 ID。

关键索引：

- `uk_home_wqe_tenant_owner_code_active(tenant_id, owner_type, owner_user_id, entry_code, delete_flag)`：同一归属范围入口编码唯一。
- `idx_home_wqe_tenant_owner_sort(tenant_id, owner_type, owner_user_id, status, delete_flag, sort_no)`：查询系统默认或用户个人快捷入口。
- `idx_home_wqe_menu_id(menu_id)`：按菜单 ID 查询入口。


## 审批中心表

审批中心业务表统一使用 `wf_*` 前缀，Flowable 自带 `ACT_*` 表只作为流程运行时数据，不直接暴露给前端。完整字段、枚举和索引以 `sql/建表脚本.sql` 为准，模块设计以 `docs/05-modules/workflow/approval-center-phase1-design.md` 和 `docs/05-modules/workflow/approval-center-phase2-data-model.md` 为准。

### `wf_process_category`

流程分类表。

重点字段：

- `category_code`：分类编码，同一租户内软删范围唯一。
- `category_name`：分类名称。
- `status`：状态，取值 `enabled`、`disabled`。

### `wf_form_definition`

FormCreate 表单定义版本表。

重点字段：

- `form_key`：表单编码。
- `version`：表单版本号。
- `schema_json`：FormCreate 规则 JSON。
- `option_json`：FormCreate option JSON。
- `status`：状态，取值 `draft`、`published`、`disabled`。

### `wf_form_instance`

FormCreate 表单实例表，用于保存发起后的表单数据、schema 快照和 option 快照。

重点字段：

- `process_instance_id`：审批实例 ID，发起后写入。
- `form_definition_id`：表单定义版本 ID。
- `form_key`、`form_name`、`form_version`：表单定义快照信息。
- `form_data_json`：当前表单数据 JSON。
- `form_schema_snapshot_json`：发起时 FormCreate 规则快照。
- `form_option_snapshot_json`：发起时 FormCreate option 快照。
- `status`：状态，取值 `draft`、`active`、`archived`。

### `wf_process_model`

流程模型版本表，用于保存简单设计器和 BPMN 设计器的流程定义元数据。

重点字段：

- `process_key`：流程编码。
- `version`：流程模型版本号。
- `designer_type`：设计器类型，取值 `simple`、`bpmn`。
- `start_scope_type`：发起范围，取值 `all`、`specified`。
- `node_json`：简单设计器节点 JSON。
- `bpmn_xml`：BPMN XML，发布时必须存在。
- `bpmn_security_status`：BPMN 安全校验状态，取值 `passed`、`failed`。
- `bpmn_security_message`：BPMN 安全校验摘要。
- `flowable_deployment_id`：Flowable 部署 ID。
- `flowable_process_definition_id`：Flowable 流程定义 ID。

### `wf_process_start_permission`

流程发起权限表，用于控制哪些用户、角色、部门或租户范围可以发起某个已发布流程。

重点字段：

- `process_model_id`：流程模型版本 ID。
- `target_type`：授权目标类型，取值 `user`、`role`、`depart`、`tenant`。
- `target_id`：授权目标 ID。
- `status`：状态，取值 `enabled`、`disabled`。

### `wf_process_node_config`

流程节点配置表。

重点字段：

- `process_model_id`：流程模型版本 ID。
- `node_id`：节点 ID，对应 BPMN `taskDefinitionKey`。
- `node_type`：节点类型，取值 `start`、`approver`、`gateway`、`end`。
- `assignee_type`：审批人类型，取值 `user`、`role`、`depart_leader`、`depart_role`、`starter_supervisor`、`starter_select`、`starter`。
- `assignee_json`：审批人配置 JSON。
- `approval_mode`：办理策略，取值 `single`、`countersign`、`orsign`。
- `assignee_resolve_mode`：执行人确定方式，取值 `all`、`select`；`all` 表示发送给全部解析人员，`select` 表示由上一步办理人在候选范围内选择实际执行人；单人审批固定按 `select` 处理。
- `reject_policy`：不通过策略，二期取值 `terminate`。
- `branch_json`：条件分支配置 JSON。
- `cc_json`：抄送配置 JSON。
- `timeout_json`：超时提醒配置 JSON。
- `attachment_json`：附件权限配置 JSON。
- `allow_transfer`、`allow_add_sign`、`allow_return`：节点动作开关。

### `wf_field_permission`

节点字段权限表，用于控制某个流程节点下 FormCreate 字段隐藏、只读或可编辑。

重点字段：

- `process_model_id`：流程模型版本 ID。
- `node_id`：节点 ID。
- `field_key`：FormCreate 字段 `field`。
- `permission`：字段权限，取值 `hidden`、`readonly`、`editable`。
- `required_flag`：当前节点是否必填。

### `wf_process_instance`

流程实例业务扩展表。

重点字段：

- `flowable_process_instance_id`：Flowable 流程实例 ID，启动 Flowable 成功后回填，初始允许为空。
- `flowable_process_definition_id`：Flowable 流程定义 ID。
- `form_instance_id`：表单实例 ID。
- `form_definition_id`：表单定义版本 ID，用于列表查询和冗余展示。
- `instance_no`：审批编号，同一租户内软删范围唯一。
- `current_task_names`：当前节点名称摘要。
- `current_assignee_names`：当前处理人姓名摘要。
- `status`：状态，取值 `draft`、`running`、`approved`、`rejected`、`withdrawn`、`terminated`；`draft` 表示发起申请已保存但尚未提交到 Flowable，`withdrawn` 表示发起人撤回。

### `wf_task`

任务业务扩展表，用于待办、已办列表和租户过滤。

重点字段：

- `flowable_task_id`：Flowable 任务 ID；发起草稿待办尚未进入 Flowable，使用 `draft:{task_id}` 本地标识。
- `node_id`：节点 ID。
- `parent_task_id`：父任务扩展 ID，转办或加签任务关联原任务。
- `task_type`：任务类型，取值 `start_draft`、`normal`、`transfer`、`add_sign`、`countersign`、`orsign`；`start_draft` 表示发起人待提交草稿。
- `approval_mode`：任务所属节点办理策略，取值 `single`、`countersign`、`orsign`。
- `task_group_id`：同一节点同一批会签或或签任务组 ID。
- `group_total`、`group_completed`：同组任务总数和已完成数摘要。
- `owner_user_id`：原处理人用户 ID，转办或加签时记录。
- `assignee_user_id`：当前处理人用户 ID；候选任务提交审批时自动认领并写入。
- `status`：状态，取值 `todo`、`done`、`transferred`、`returned`、`canceled`、`withdrawn`。
- `due_time`：超时截止时间。
- `last_remind_time`、`remind_count`：超时提醒防重复字段。
- `claim_time`：自动认领时间。
- `complete_time`：完成时间。

关键索引：

- `idx_wft_tenant_assignee_status_time(tenant_id, assignee_user_id, status, delete_flag, create_time)`：待办/已办按处理人和状态查询的基础索引。
- `idx_wft_tenant_instance_status(tenant_id, process_instance_id, status, delete_flag)`：按流程实例聚合任务状态。
- `idx_wft_tenant_assignee_status_complete(tenant_id, assignee_user_id, status, delete_flag, complete_time, update_time, create_time)`：我的已办按办理时间倒序查询。
- `idx_wft_tenant_instance_status_complete(tenant_id, process_instance_id, status, delete_flag, complete_time, update_time, create_time)`：我的已办按流程实例去重取最后办理任务。

### `wf_process_instance_assignee`

流程实例节点审批人快照表，用于保存运行时选择的审批人，避免组织关系变更影响已流转实例。

重点字段：

- `process_instance_id`：审批实例 ID。
- `process_model_id`：流程模型版本 ID。
- `node_id`、`node_name`：节点快照。
- `assignee_type`：审批人类型快照。
- `assignee_user_id`、`assignee_username`、`assignee_realname`：选定审批人快照。
- `source_type`、`source_id`：审批人来源。
- `select_type`：选择方式，取值 `single`、`multiple`。
- `status`：状态，取值 `active`、`canceled`。

### `wf_task_candidate`

任务候选人表，用于角色、部门负责人、部门岗位等解析出多人且明确启用候选池策略时，支撑“我的待办”和提交审批时自动认领。

重点字段：

- `task_id`：任务扩展 ID。
- `candidate_user_id`：候选处理人用户 ID。
- `source_type`：来源类型，取值 `user`、`role`、`depart_leader`、`depart_role`、`starter_supervisor`、`starter_select`。
- `status`：状态，取值 `active`、`claimed`、`canceled`。

### `wf_approval_record`

审批记录表。

重点字段：

- `process_instance_id`：审批实例 ID。
- `task_id`：任务扩展 ID。
- `action`：审批动作，取值 `save_draft`、`start`、`approve`、`reject`、`return`、`transfer`、`add_sign`、`withdraw`、`cc`、`urge`、`timeout_remind`、`task_cancel`、`branch_match`、`attachment_upload`、`attachment_delete`、`system_complete`。
- `operator_user_id`：操作人用户 ID。
- `target_user_id`：目标用户 ID，转办或加签时使用。
- `target_node_id`、`target_node_name`：退回目标节点。
- `form_data_snapshot_json`：操作时表单数据快照。
- `operate_time`：操作时间。

### `wf_admin_operation_record`

流程监控维护记录表，用于记录管理员改派、终止、补发通知等维护动作。该表不替代审批记录表，审批动作仍写入 `wf_approval_record`。

重点字段：

- `process_instance_id`：审批实例 ID。
- `task_id`：任务扩展 ID；终止流程等实例级维护动作可为空。
- `operation_type`：维护动作，取值 `reassign`、`terminate`、`resend_notice`。
- `operation_reason`：维护原因，必填。
- `before_snapshot_json`：动作前关键数据快照，例如原处理人、任务状态、流程状态。
- `after_snapshot_json`：动作后关键数据快照，例如新处理人、终止状态、通知结果。
- `operator_user_id`、`operator_username`、`operator_realname`：维护操作人快照。
- `operate_time`：维护时间。
- `status`：维护结果，取值 `success`、`failed`。
- `error_message`：失败原因。

### `wf_cc_record`

审批抄送记录表，用于“我的抄送”、审批详情访问权和抄送已读状态。

重点字段：

- `process_instance_id`：审批实例 ID。
- `process_model_id`：流程模型版本 ID。
- `task_id`：触发抄送的任务 ID。
- `node_id`、`node_name`：触发节点。
- `trigger_action`：触发动作，取值 `start`、`approve`、`process_finished`、`manual`。
- `source_type`、`source_id`：抄送来源。
- `receiver_user_id`、`receiver_username`、`receiver_realname`：抄送接收人。
- `status`：状态，取值 `unread`、`read`、`canceled`。
- `read_time`：阅读时间。
- `message_id`：关联站内消息 ID。

### `wf_reminder_record`

催办和超时提醒记录表，用于防重复提醒、消息追踪和审批详情展示。

重点字段：

- `process_instance_id`：审批实例 ID。
- `task_id`：任务扩展 ID。
- `flowable_task_id`：Flowable 任务 ID。
- `remind_type`：提醒类型，取值 `urge`、`timeout`。
- `sender_user_id`、`sender_username`、`sender_realname`：发送人；系统超时提醒可为空或 `system`。
- `receiver_user_id`、`receiver_username`、`receiver_realname`：接收人。
- `message_id`：关联站内消息 ID。
- `remind_round`：第几轮提醒。
- `operate_time`：提醒时间。

### `wf_attachment`

审批附件表，用于记录审批语义和权限，文件元数据仍以 `sys_files` 为准。

重点字段：

- `process_instance_id`：审批实例 ID。
- `task_id`：任务扩展 ID。
- `approval_record_id`：审批记录 ID。
- `node_id`、`node_name`：上传节点。
- `file_id`：文件 ID，对应 `sys_files.id`。
- `file_relation_id`：文件业务关联 ID，对应 `sys_file_relation.id`。
- `attachment_source`：来源，取值 `start`、`task`、`comment`。
- `uploader_user_id`、`uploader_username`、`uploader_realname`：上传人。
- `status`：状态，取值 `active`、`deleted`。

### `wf_branch_record`

条件分支命中记录表，用于流程图高亮、审计和排查。

重点字段：

- `process_instance_id`：审批实例 ID。
- `process_model_id`：流程模型版本 ID。
- `source_node_id`、`source_node_name`：分支来源节点。
- `branch_id`、`branch_name`：命中分支。
- `target_node_id`、`target_node_name`：目标节点。
- `condition_snapshot_json`：判断条件快照。
- `form_data_snapshot_json`：判断时表单数据快照。
- `matched_time`：命中时间。

### `wf_archive_record`

流程归档记录表，用于把正常结束或人工确认归档的流程实例纳入档案口径查询。归档记录保存列表查询所需快照，不改变流程实例原状态。

重点字段：

- `process_instance_id`：流程实例 ID，同一租户同一有效实例只允许一条归档记录。
- `process_model_id`：流程模型版本 ID。
- `category_id`、`category_name`：归档时流程分类快照，`category_id` 对应 `wf_process_category.id`。
- `process_key`、`process_name`、`process_version`：归档时流程定义编码、名称和版本快照。
- `form_instance_id`、`form_definition_id`：表单实例和表单定义版本 ID。
- `instance_no`、`instance_title`：归档时审批编号和实例标题快照。
- `starter_user_id`、`starter_username`、`starter_realname`：发起人快照。
- `instance_status`：归档时流程实例状态，对应 `wf_process_instance.status`，取值 `approved`、`rejected`、`terminated`；自动归档覆盖正常结束实例，手动归档覆盖已结束且未归档实例。
- `process_start_time`、`process_end_time`：流程发起和结束时间快照。
- `archive_source`：归档来源，取值 `auto`、`monitor_manual`、`archive_manual`。
- `archive_reason`：归档说明。
- `archiver_user_id`、`archiver_username`、`archiver_realname`：归档人快照，自动归档可为空或系统用户。
- `archive_time`：归档时间。

## `sys_log`

操作日志表。

重点字段：

- `tenant_id`
- `log_type`
- `operate_type`
- `userid`
- `username`
- `ip`
- `request_url`
- `request_param`
- `create_time`

## 初始化脚本

- `sql/建表脚本.sql`：基础表结构。
- `sql/工作台删除历史操作风险预警.sql`：已部署库移除历史操作、风险预警卡片及旧权限授权。
- `sql/工作台新增我的收藏卡片.sql`：已部署库补充我的收藏卡片、收藏时间字段和权限授权。
