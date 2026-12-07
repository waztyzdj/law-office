-- 案件查询与编辑权限，适用于新库和已安装五个旧按钮的库。与新版本应用配套发布。
-- 按钮挂在对应菜单下，先执行本脚本时由「案件管理菜单.sql」补挂。新增目录权限由管理员按角色分配。
DROP TEMPORARY TABLE IF EXISTS case_permission_migration;
CREATE TEMPORARY TABLE case_permission_migration (
    old_id varchar(64) PRIMARY KEY,
    new_id varchar(64) NOT NULL
);

START TRANSACTION;

SET @case_menu_list = (SELECT id FROM sys_permission WHERE url='/case/management' AND menu_type=1 AND delete_flag=0 ORDER BY id LIMIT 1);
SET @case_menu_cause = (SELECT id FROM sys_permission WHERE url='/case/cause' AND menu_type=1 AND delete_flag=0 ORDER BY id LIMIT 1);
SET @case_menu_project = (SELECT id FROM sys_permission WHERE url='/case/project-type' AND menu_type=1 AND delete_flag=0 ORDER BY id LIMIT 1);

INSERT INTO sys_permission
    (id, parent_id, name, is_route, menu_type, perms, perms_type, sort_no, is_leaf, hidden, status, description, create_by, create_time, delete_flag)
SELECT UUID(), p.parent_id, p.name, 0, 2, p.code, '0', p.sort_no, 1, 1, '1', p.description, 'system', NOW(), 0
FROM (
    SELECT @case_menu_list AS parent_id, '案件查询' AS name, 'case:view' AS code, 10 AS sort_no, '查询有权查看的案件、附件和审批历史' AS description
    UNION ALL SELECT @case_menu_list, '案件编辑', 'case:edit', 20, '查询、新建和维护有权办理的案件，管理员可调整办理中成员'
    UNION ALL SELECT @case_menu_cause, '案由查询', 'case:cause:view', 10, '查询本租户刑事、民事、行政和仲裁案由'
    UNION ALL SELECT @case_menu_cause, '案由编辑', 'case:cause:edit', 20, '查询、新增、修改和删除本租户案由'
    UNION ALL SELECT @case_menu_project, '项目类型查询', 'case:project-type:view', 10, '查询本租户非诉项目类型'
    UNION ALL SELECT @case_menu_project, '项目类型编辑', 'case:project-type:edit', 20, '查询、新增、修改和删除本租户非诉项目类型'
) p
WHERE NOT EXISTS (SELECT 1 FROM sys_permission existing WHERE existing.perms=p.code AND existing.menu_type=2 AND existing.delete_flag=0);

UPDATE sys_permission SET description='查询、新建和维护有权办理的案件，管理员可调整办理中成员'
WHERE menu_type=2 AND delete_flag=0 AND perms='case:edit' AND description='查询、新建和维护有权办理的案件，管理员可维护案由及调整办理中成员';

UPDATE sys_permission SET parent_id=@case_menu_list
WHERE @case_menu_list IS NOT NULL AND menu_type=2 AND delete_flag=0 AND perms IN ('case:view','case:edit')
  AND NOT (parent_id <=> @case_menu_list);
UPDATE sys_permission SET parent_id=@case_menu_cause
WHERE @case_menu_cause IS NOT NULL AND menu_type=2 AND delete_flag=0 AND perms IN ('case:cause:view','case:cause:edit')
  AND NOT (parent_id <=> @case_menu_cause);
UPDATE sys_permission SET parent_id=@case_menu_project
WHERE @case_menu_project IS NOT NULL AND menu_type=2 AND delete_flag=0 AND perms IN ('case:project-type:view','case:project-type:edit')
  AND NOT (parent_id <=> @case_menu_project);

-- 保留现有查询和编辑按钮的 ID。仅将仍有效的旧授权转到新按钮。
INSERT INTO case_permission_migration (old_id, new_id)
SELECT old_p.id, MIN(new_p.id)
FROM sys_permission old_p JOIN sys_permission new_p
  ON new_p.perms = CASE old_p.perms WHEN 'case:review' THEN 'case:view' WHEN 'case:manage' THEN 'case:edit' END
WHERE old_p.menu_type=2 AND old_p.delete_flag=0 AND old_p.status='1'
  AND new_p.menu_type=2 AND new_p.delete_flag=0
GROUP BY old_p.id;

-- 角色授权。保留已有目标授权及其数据规则。
INSERT INTO sys_role_permission
    (id, tenant_id, role_id, permission_id, data_rule_ids, create_by, create_time, delete_flag)
SELECT UUID(), src.tenant_id, src.role_id, src.new_id, src.data_rule_ids, 'system', NOW(), 0
FROM (
    SELECT old_grant.*, m.new_id, ROW_NUMBER() OVER (
        PARTITION BY old_grant.tenant_id, old_grant.role_id, m.new_id ORDER BY old_grant.id
    ) AS row_num
    FROM sys_role_permission old_grant
    JOIN case_permission_migration m ON m.old_id = old_grant.permission_id
    WHERE old_grant.delete_flag = 0
) src
WHERE src.row_num = 1 AND NOT EXISTS (
    SELECT 1 FROM sys_role_permission existing
    WHERE existing.tenant_id <=> src.tenant_id AND existing.role_id = src.role_id
      AND existing.permission_id = src.new_id AND existing.delete_flag = 0
);

-- 部门授权。保留已有目标授权及其数据规则。
INSERT INTO sys_depart_permission
    (id, tenant_id, depart_id, permission_id, data_rule_ids, create_by, create_time, delete_flag)
SELECT UUID(), src.tenant_id, src.depart_id, src.new_id, src.data_rule_ids, 'system', NOW(), 0
FROM (
    SELECT old_grant.*, m.new_id, ROW_NUMBER() OVER (
        PARTITION BY old_grant.tenant_id, old_grant.depart_id, m.new_id ORDER BY old_grant.id
    ) AS row_num
    FROM sys_depart_permission old_grant
    JOIN case_permission_migration m ON m.old_id = old_grant.permission_id
    WHERE old_grant.delete_flag = 0
) src
WHERE src.row_num = 1 AND NOT EXISTS (
    SELECT 1 FROM sys_depart_permission existing
    WHERE existing.tenant_id <=> src.tenant_id AND existing.depart_id = src.depart_id
      AND existing.permission_id = src.new_id AND existing.delete_flag = 0
);

-- 部门角色授权。保留已有目标授权及其数据规则。
INSERT INTO sys_depart_role_permission
    (id, tenant_id, role_id, depart_id, permission_id, data_rule_ids, create_by, create_time, delete_flag)
SELECT UUID(), src.tenant_id, src.role_id, src.depart_id, src.new_id, src.data_rule_ids, 'system', NOW(), 0
FROM (
    SELECT old_grant.*, m.new_id, ROW_NUMBER() OVER (
        PARTITION BY old_grant.tenant_id, old_grant.role_id, m.new_id ORDER BY old_grant.id
    ) AS row_num
    FROM sys_depart_role_permission old_grant
    JOIN case_permission_migration m ON m.old_id = old_grant.permission_id
    WHERE old_grant.delete_flag = 0
) src
WHERE src.row_num = 1 AND NOT EXISTS (
    SELECT 1 FROM sys_depart_role_permission existing
    WHERE existing.tenant_id <=> src.tenant_id AND existing.role_id = src.role_id
      AND existing.permission_id = src.new_id AND existing.delete_flag = 0
);

-- 以下为上线复核清单。原案由专管角色不会自动获得新建案件权限；
-- 原案件管理角色的全租户范围与受控人员变更改由当前租户管理员身份决定。
SELECT assigned.grant_type, assigned.tenant_id, assigned.subject_id, p.perms AS legacy_permission
FROM (
    SELECT '角色' AS grant_type, tenant_id, role_id AS subject_id, permission_id FROM sys_role_permission WHERE delete_flag=0
    UNION ALL SELECT '部门', tenant_id, depart_id, permission_id FROM sys_depart_permission WHERE delete_flag=0
    UNION ALL SELECT '部门角色', tenant_id, role_id, permission_id FROM sys_depart_role_permission WHERE delete_flag=0
) AS assigned
JOIN sys_permission p ON p.id=assigned.permission_id
WHERE p.menu_type=2 AND p.delete_flag=0 AND p.status='1' AND p.perms IN ('case:cause:manage','case:manage');

-- 旧关联保留以便核对，权限节点逻辑删除后不再参与授权和菜单树。
UPDATE sys_permission SET status='0', delete_flag=1, delete_time=NOW(), delete_by='system'
WHERE menu_type=2 AND delete_flag=0 AND perms IN ('case:manage','case:review','case:cause:manage');

COMMIT;
DROP TEMPORARY TABLE case_permission_migration;
