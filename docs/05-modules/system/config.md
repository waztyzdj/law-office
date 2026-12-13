# 配置项管理

## 功能说明

配置项管理按当前租户维护配置项编码、名称和值，使用系统管理菜单 `/system/config`。后端通用 CRUD 资源为 `/config`。

## 代码入口

- Controller：`backend/src/main/java/com/lawoffice/system/controller/SysConfigController.java`
- Service：`backend/src/main/java/com/lawoffice/system/service/impl/SysConfigServiceImpl.java`
- Entity：`backend/src/main/java/com/lawoffice/system/entity/SysConfig.java`
- 前端 API：`frontend/src/api/system/config.ts`
- 前端页面：`frontend/src/views/system/config/index.vue`

## 数据表

- `sys_config`

## 关键规则

- 配置项通过 `tenant_id` 隔离，同一租户的 `config_code` 唯一。
- 保存、批量保存和导入时均以请求上下文中的租户 ID 覆盖提交值；编码、名称和值均必填。
- 默认租户 `0` 的配置项是新增租户初始化模板。初始化时按编码补齐，不覆盖租户的有效自定义值；遇到已逻辑删除的模板项时恢复后补齐默认值。
- 默认租户新增或编辑配置项时，按现有字典同步方式向所有启用租户补齐缺失配置，保留已有有效配置值。
- 配置 `RetentionRatio` 表示预留款比例，值为 0 至 1 的小数，最多 8 位小数。`0.1` 表示 10%，缺失时读取结果为 `0`。
- 发票业务通过 `ISysConfigService.getRetentionRatio(String tenantId)` 读取比例；无效存量值会被拒绝，避免按错误比例计算。

## 数据库迁移

新环境先在 `sql/建表脚本.sql` 中创建表，再运行 `sql/sys_config_upgrade.sql` 初始化默认配置、配置项菜单和权限。历史环境运行同一可重复执行脚本，为默认租户和当前未删除租户补入缺失的 `RetentionRatio=0`，并登记配置项菜单、查询/编辑权限及系统管理员授权。
