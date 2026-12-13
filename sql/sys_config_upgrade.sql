-- 配置项管理升级，可重复执行。RetentionRatio以0至1的小数保存，0.1表示10%，最多8位小数。
CREATE TABLE IF NOT EXISTS `sys_config`
(
    `id`           varchar(64)   NOT NULL COMMENT '主键id',
    `tenant_id`    varchar(64)   NOT NULL DEFAULT '0' COMMENT '租户ID',
    `config_code`  varchar(100)  NOT NULL COMMENT '配置项编码，租户内唯一',
    `config_name`  varchar(100)  NOT NULL COMMENT '配置项名称',
    `config_value` varchar(2000) NOT NULL COMMENT '配置项值；RetentionRatio为0至1的小数比例，最多8位小数',
    `create_by`    varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time`  datetime DEFAULT NULL COMMENT '创建时间',
    `update_by`    varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time`  datetime DEFAULT NULL COMMENT '更新时间',
    `delete_flag`  int NOT NULL DEFAULT 0 COMMENT '删除标志，0有效，1已删除',
    `delete_time`  datetime DEFAULT NULL COMMENT '删除时间',
    `delete_by`    varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_config_tenant_code` (`tenant_id`, `config_code`),
    KEY `idx_sys_config_tenant_active` (`tenant_id`, `delete_flag`)
) ENGINE=InnoDB COMMENT='租户配置项';

START TRANSACTION;

-- 同时补齐默认租户0和所有未删除租户（包括停用租户），保留已存在的配置值。
INSERT INTO sys_config
    (id, tenant_id, config_code, config_name, config_value, create_by, create_time, delete_flag)
SELECT UUID(), tenants.id, 'RetentionRatio', '预留款比例', '0', 'system', NOW(), 0
FROM (SELECT '0' AS id UNION SELECT id FROM sys_tenant WHERE delete_flag=0) tenants
WHERE NOT EXISTS (SELECT 1 FROM sys_config existing
                  WHERE existing.tenant_id=tenants.id AND existing.config_code='RetentionRatio');

SET @config_menu_parent = (SELECT id FROM sys_permission
                          WHERE url='/system' AND delete_flag=0 ORDER BY id LIMIT 1);

INSERT INTO sys_permission
    (id, parent_id, name, url, component, component_name, menu_type, is_route, icon, sort_no,
     is_leaf, status, create_by, create_time, delete_flag)
SELECT UUID(), @config_menu_parent, '配置项管理', '/system/config', '/system/config/index',
       'SystemConfig', 1, 1, 'lucide:settings', 85, 0, '1', 'system', NOW(), 0
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE url='/system/config' AND delete_flag=0);

SET @config_menu_id = (SELECT id FROM sys_permission WHERE url='/system/config' AND delete_flag=0 ORDER BY id LIMIT 1);

INSERT INTO sys_permission
    (id, parent_id, name, is_route, menu_type, perms, perms_type, sort_no, is_leaf,
     hidden, status, create_by, create_time, delete_flag)
SELECT UUID(), @config_menu_id, p.name, 0, 2, p.code, '0', p.sort_no, 1, 1, '1', 'system', NOW(), 0
FROM (SELECT '配置项查询' AS name, 'config:view' AS code, 10 AS sort_no
      UNION ALL SELECT '配置项编辑', 'config:edit', 20) p
WHERE NOT EXISTS (SELECT 1 FROM sys_permission existing
                  WHERE existing.perms=p.code AND existing.menu_type=2 AND existing.delete_flag=0);

UPDATE sys_permission SET parent_id=@config_menu_id
WHERE perms IN ('config:view','config:edit') AND menu_type=2 AND delete_flag=0;

-- 系统管理员保留全量管理能力，其他角色通过既有角色/租户管理员授权入口配置。
INSERT INTO sys_role_permission
    (id, tenant_id, role_id, permission_id, create_by, create_time, delete_flag)
SELECT UUID(), r.tenant_id, r.id, p.id, 'system', NOW(), 0
FROM sys_role r JOIN sys_permission p
  ON (p.id=@config_menu_id OR p.perms IN ('config:view','config:edit')) AND p.delete_flag=0
WHERE r.role_code='ADMIN' AND r.delete_flag=0
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission existing
                  WHERE existing.tenant_id=r.tenant_id AND existing.role_id=r.id
                    AND existing.permission_id=p.id AND existing.delete_flag=0);

COMMIT;
