-- 初始化案件管理菜单，按钮由「案件管理权限.sql」初始化。两者可重复或交换顺序执行。
START TRANSACTION;

INSERT INTO sys_permission
    (id, name, url, component, component_name, redirect, menu_type, is_route, icon, sort_no, is_leaf, status, create_by, create_time, delete_flag)
SELECT UUID(), '案件管理', '/case', 'BasicLayout', 'Case', NULL, 0, 1, 'lucide:briefcase', 14, 0, '1', 'system', NOW(), 0
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE url='/case' AND delete_flag=0);

SET @case_menu_root = (SELECT id FROM sys_permission WHERE url='/case' AND delete_flag=0 LIMIT 1);

-- 由路由根据用户可见的第一个子菜单跳转，兼容仅分配目录管理菜单的角色。
UPDATE sys_permission SET redirect=NULL
WHERE id=@case_menu_root AND redirect='/case/management';

INSERT INTO sys_permission
    (id, parent_id, name, url, component, component_name, menu_type, is_route, icon, sort_no, is_leaf, status, create_by, create_time, delete_flag)
SELECT UUID(), @case_menu_root, '案件列表', '/case/management', '/case/management/index', 'CaseManagement', 1, 1, 'lucide:clipboard-list', 10, 0, '1', 'system', NOW(), 0
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE url='/case/management' AND delete_flag=0);

INSERT INTO sys_permission
    (id, parent_id, name, url, component, component_name, menu_type, is_route, icon, sort_no, is_leaf, status, create_by, create_time, delete_flag)
SELECT UUID(), @case_menu_root, m.name, m.url, m.component, m.component_name, 1, 1, m.icon, m.sort_no, 0, '1', 'system', NOW(), 0
FROM (
    SELECT '案由管理' AS name, '/case/cause' AS url, '/case/cause/index' AS component, 'CaseCause' AS component_name, 'lucide:scale' AS icon, 20 AS sort_no
    UNION ALL SELECT '项目类型管理', '/case/project-type', '/case/project-type/index', 'CaseProjectType', 'lucide:folder-tree', 30
) m
WHERE NOT EXISTS (SELECT 1 FROM sys_permission existing WHERE existing.url=m.url AND existing.delete_flag=0);

-- 权限脚本先执行时，将已创建的按钮挂到相应菜单。
UPDATE sys_permission button
JOIN sys_permission menu ON menu.url = CASE
    WHEN button.perms IN ('case:view', 'case:edit') THEN '/case/management'
    WHEN button.perms IN ('case:cause:view', 'case:cause:edit') THEN '/case/cause'
    WHEN button.perms IN ('case:project-type:view', 'case:project-type:edit') THEN '/case/project-type'
END AND menu.menu_type=1 AND menu.delete_flag=0
SET button.parent_id=menu.id
WHERE button.delete_flag=0 AND button.menu_type=2 AND NOT (button.parent_id <=> menu.id);

COMMIT;
