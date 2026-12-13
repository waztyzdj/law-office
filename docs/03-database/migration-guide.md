# 数据库变更规范

## SQL 文件

当前建表脚本位于：

```text
sql/建表脚本.sql
```

新环境执行基础建表脚本后运行 `sql/sys_config_upgrade.sql`，初始化默认租户和当前租户的预留款比例配置及配置项菜单。历史环境运行同一脚本补齐缺失数据和权限。

## 发票分配退回升级

部署分配异议退回功能前，在目标库已执行 `case_lifecycle_workbench_upgrade.sql`、`case_invoice_application_upgrade.sql`、`case_application_review_upgrade.sql` 并已具备站内消息表后，执行 [case_invoice_allocation_return_upgrade.sql](../../sql/case_invoice_allocation_return_upgrade.sql)。脚本同步发票状态注释，将仍为 `pending` 且当前有效分配中存在 `rejected` 的历史发票退回为 `rejected`，每张匹配发票的版本加一，并结束相关分配确认及发票申请消息动作。

脚本可重复执行，已处理发票通过状态条件避免再次推进版本。主办律师调整待办由发票、当前有效拒绝分配和主办关系实时派生，迁移完成后可直接从待办打开原申请调整重提。

## 变更流程

1. 修改或新增 SQL。
2. 同步更新 Entity、Req、VO、Mapper 和 Service。
3. 同步更新前端表单、表格列、接口类型。
4. 更新 `docs/03-database/` 和对应模块文档。
5. 涉及权限、菜单、字典初始化数据时，同步更新接口和前端权限常量。

## 设计要求

- 新表必须包含主键和必要审计字段。
- 多租户业务表必须包含 `tenant_id`。
- 高频查询字段必须建立索引。
- 唯一业务约束必须建立唯一索引。
- 字段长度要与前端校验、Req 校验保持一致。
