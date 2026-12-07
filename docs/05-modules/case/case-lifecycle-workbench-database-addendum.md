# 案件详情工作台数据库补充

案件详情工作台的结案和归档业务补充两张表：

- `case_close_application`：保存结案申请编号、结案申请人、风控审核、财务审核、审核意见、结案完成时间和并发版本。结案材料通过 `case_closure_material` 关联文件。
- `case_archive_record`：保存卷宗归档编号、归档阶段实例、提交人、审核人、归档意见和归档完成时间。

两张表都通过 `tenant_id`、`case_id` 关联案件主表，通过 `stage_instance_id` 关联通用阶段实例；不覆盖案件变更审计，也不重复建立文件元数据表。字段和索引已包含在 `sql/case_lifecycle_workbench_upgrade.sql` 中。
