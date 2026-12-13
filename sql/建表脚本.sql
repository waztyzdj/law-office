CREATE TABLE `sys_category`
(
    `id`          varchar(64) NOT NULL,
    `pid`         varchar(64) DEFAULT NULL COMMENT '父级节点',
    `name`        varchar(64) DEFAULT NULL COMMENT '类型名称',
    `code`        varchar(64) DEFAULT NULL COMMENT '类型编码',
    `create_by`   varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime    DEFAULT NULL COMMENT '创建日期',
    `update_by`   varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime    DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int         DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime    DEFAULT NULL COMMENT '删除时间',
    `delete_by`   varchar(64) DEFAULT NULL COMMENT '删除人',
    `has_child`   varchar(8)  DEFAULT NULL COMMENT '是否有子节点',
    `tenant_id`   varchar(64) DEFAULT '0' COMMENT '租户ID',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_sc_tenant_code` (`tenant_id`, `code`) USING BTREE,
    KEY `idx_sc_code` (`code`) USING BTREE
) ENGINE = InnoDB COMMENT ='通用类型表';


CREATE TABLE `sys_depart`
(
    `id`               varchar(64) NOT NULL COMMENT 'ID',
    `parent_id`        varchar(64)          DEFAULT NULL COMMENT '父机构ID',
    `depart_name`      varchar(64) NOT NULL COMMENT '机构/部门名称',
    `depart_name_en`   varchar(1024)        DEFAULT NULL COMMENT '英文名',
    `depart_name_abbr` varchar(1024)        DEFAULT NULL COMMENT '缩写',
    `depart_order`     int                  DEFAULT '0' COMMENT '排序',
    `description`      varchar(1024)        DEFAULT NULL COMMENT '描述',
    `org_type`         varchar(16)          DEFAULT NULL COMMENT '类型 1-公司 2-分公司 3-子公司 4-组织机构 5-部门 6-子部门 7-组 8-岗位',
    `org_code`         varchar(64) NOT NULL COMMENT '机构编码',
    `mobile`           varchar(64)          DEFAULT NULL COMMENT '手机号',
    `fax`              varchar(64)          DEFAULT NULL COMMENT '传真',
    `address`          varchar(64)          DEFAULT NULL COMMENT '地址',
    `memo`             varchar(1024)        DEFAULT NULL COMMENT '备注',
    `status`           varchar(8)           DEFAULT NULL COMMENT '状态（1启用，0不启用）',
    `create_by`        varchar(64)          DEFAULT NULL COMMENT '创建人',
    `create_time`      datetime             DEFAULT NULL COMMENT '创建日期',
    `update_by`        varchar(64)          DEFAULT NULL COMMENT '更新人',
    `update_time`      datetime             DEFAULT NULL COMMENT '更新日期',
    `delete_flag`      int                  DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`      datetime             DEFAULT NULL COMMENT '删除时间',
    `delete_by`        varchar(64)          DEFAULT NULL COMMENT '删除人',
    `tenant_id`        varchar(64)                  DEFAULT '0' COMMENT '租户ID',
    `iz_leaf`          tinyint(1)           DEFAULT '0' COMMENT '是否有叶子节点: 1是0否',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_sd_tenant_org_code_active` (`tenant_id`, `org_code`, `delete_flag`) USING BTREE,
    KEY `idx_sd_parent_id` (`parent_id`) USING BTREE,
    KEY `idx_sd_tenant_parent_order` (`tenant_id`, `parent_id`, `depart_order`) USING BTREE,
    KEY `idx_sd_depart_order` (`depart_order`) USING BTREE
) ENGINE = InnoDB COMMENT ='组织机构表';


CREATE TABLE `sys_depart_permission`
(
    `id`            varchar(64) NOT NULL,
    `depart_id`     varchar(64)   DEFAULT NULL COMMENT '部门id',
    `permission_id` varchar(64)   DEFAULT NULL COMMENT '权限id',
    `data_rule_ids` varchar(1024) DEFAULT NULL COMMENT '数据规则id',
    `create_by`     varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time`   datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`     varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time`   datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`   int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`   datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`     varchar(64)   DEFAULT NULL COMMENT '删除人',
    `tenant_id`     varchar(64)   DEFAULT '0' COMMENT '租户ID',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_sdp_tenant_depart_permission_active` (`tenant_id`, `depart_id`, `permission_id`, `delete_flag`) USING BTREE,
    KEY `idx_sdp_depart_id` (`depart_id`) USING BTREE,
    KEY `idx_sdp_permission_id` (`permission_id`) USING BTREE,
    KEY `idx_sdp_tenant_id` (`tenant_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='部门权限表';


CREATE TABLE `sys_depart_role`
(
    `id`               varchar(64) NOT NULL,
    `depart_id`        varchar(64)   DEFAULT NULL COMMENT '部门id',
    `role_name`        varchar(1024) DEFAULT NULL COMMENT '部门角色名称',
    `role_code`        varchar(64)   DEFAULT NULL COMMENT '部门角色编码',
    `workflow_enabled` tinyint(1)  NOT NULL DEFAULT '0' COMMENT '是否可作为审批岗位：0-否，1-是',
    `description`      varchar(1024) DEFAULT NULL COMMENT '描述',
    `create_by`        varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time`      datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`        varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time`      datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`      int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`      datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`        varchar(64)   DEFAULT NULL COMMENT '删除人',
    `tenant_id`        varchar(64)   DEFAULT '0' COMMENT '租户ID',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_sdr_tenant_depart_role_code_active` (`tenant_id`, `depart_id`, `role_code`, `delete_flag`) USING BTREE,
    KEY `idx_sdr_depart_id` (`depart_id`) USING BTREE,
    KEY `idx_sdr_tenant_depart_workflow` (`tenant_id`, `depart_id`, `workflow_enabled`, `delete_flag`) USING BTREE,
    KEY `idx_sdr_tenant_id` (`tenant_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='部门角色表';


CREATE TABLE `sys_depart_role_permission`
(
    `id`            varchar(64) NOT NULL,
    `depart_id`     varchar(64)   DEFAULT NULL COMMENT '部门id',
    `role_id`       varchar(64)   DEFAULT NULL COMMENT '角色id',
    `permission_id` varchar(64)   DEFAULT NULL COMMENT '权限id',
    `data_rule_ids` varchar(1024) DEFAULT NULL COMMENT '数据权限ids',
    `operate_date`  datetime      DEFAULT NULL COMMENT '操作时间',
    `operate_ip`    varchar(64)   DEFAULT NULL COMMENT '操作ip',
    `create_by`     varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time`   datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`     varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time`   datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`   int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`   datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`     varchar(64)   DEFAULT NULL COMMENT '删除人',
    `tenant_id`     varchar(64)   DEFAULT '0' COMMENT '租户ID',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_sdrp_tenant_role_permission_active` (`tenant_id`, `role_id`, `permission_id`, `delete_flag`) USING BTREE,
    KEY `idx_sdrp_depart_id` (`depart_id`) USING BTREE,
    KEY `idx_sdrp_role_per_id` (`role_id`, `permission_id`) USING BTREE,
    KEY `idx_sdrp_role_id` (`role_id`) USING BTREE,
    KEY `idx_sdrp_per_id` (`permission_id`) USING BTREE,
    KEY `idx_sdrp_tenant_id` (`tenant_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='部门角色权限表';


CREATE TABLE `sys_depart_role_user`
(
    `id`          varchar(64) NOT NULL COMMENT '主键id',
    `user_id`     varchar(64) DEFAULT NULL COMMENT '用户id',
    `drole_id`    varchar(64) DEFAULT NULL COMMENT '角色id',
    `create_by`   varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime    DEFAULT NULL COMMENT '创建时间',
    `update_by`   varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime    DEFAULT NULL COMMENT '更新时间',
    `delete_flag` int         DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime    DEFAULT NULL COMMENT '删除时间',
    `delete_by`   varchar(64) DEFAULT NULL COMMENT '删除人',
    `tenant_id`   varchar(64) DEFAULT '0' COMMENT '租户ID',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_sdru_tenant_role_user_active` (`tenant_id`, `drole_id`, `user_id`, `delete_flag`) USING BTREE,
    KEY `idx_sdru_drole_id` (`drole_id`) USING BTREE,
    KEY `idx_sdru_user_id` (`user_id`) USING BTREE,
    KEY `idx_sdru_tenant_id` (`tenant_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='部门角色用户表';


CREATE TABLE `sys_config`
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


CREATE TABLE `sys_dict`
(
    `id`          varchar(64) NOT NULL,
    `dict_name`   varchar(64) NOT NULL COMMENT '字典名称',
    `dict_code`   varchar(64) NOT NULL COMMENT '字典编码',
    `description` varchar(1024) DEFAULT NULL COMMENT '描述',
    `create_by`   varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time` datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`   varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time` datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag` int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`   varchar(64)   DEFAULT NULL COMMENT '删除人',
    `tenant_id`   varchar(64)   DEFAULT '0' COMMENT '租户ID',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_sd_tenant_dict_code` (`tenant_id`, `dict_code`) USING BTREE
) ENGINE = InnoDB COMMENT ='字典表';


CREATE TABLE `sys_dict_item`
(
    `id`          varchar(64) NOT NULL,
    `dict_id`     varchar(64)   DEFAULT NULL COMMENT '字典id',
    `item_text`   varchar(64) NOT NULL COMMENT '字典项文本',
    `item_value`  varchar(64) NOT NULL COMMENT '字典项值',
    `description` varchar(1024) DEFAULT NULL COMMENT '描述',
    `sort_order`  int           DEFAULT NULL COMMENT '排序',
    `status`      int           DEFAULT NULL COMMENT '状态（1启用 0不启用）',
    `create_by`   varchar(64)   DEFAULT NULL,
    `create_time` datetime      DEFAULT NULL,
    `update_by`   varchar(64)   DEFAULT NULL,
    `update_time` datetime      DEFAULT NULL,
    `delete_flag` int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`   varchar(64)   DEFAULT NULL COMMENT '删除人',
    `tenant_id`   varchar(64)   DEFAULT '0' COMMENT '租户ID',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_sdi_role_dict_id` (`dict_id`) USING BTREE,
    KEY `idx_sdi_role_sort_order` (`sort_order`) USING BTREE,
    KEY `idx_sdi_status` (`status`) USING BTREE,
    KEY `idx_sdi_dict_val` (`dict_id`, `item_value`) USING BTREE,
    KEY `idx_sdi_tenant_id` (`tenant_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='字典明细表';


INSERT INTO `sys_dict`
(`id`, `dict_name`, `dict_code`, `description`, `delete_flag`, `tenant_id`)
VALUES
('sys_depart_org_type', '机构类型', 'sys_depart_org_type', '组织机构类型字典', 0, '0')
ON DUPLICATE KEY UPDATE
    `dict_name` = VALUES(`dict_name`),
    `description` = VALUES(`description`),
    `delete_flag` = VALUES(`delete_flag`),
    `tenant_id` = VALUES(`tenant_id`);

INSERT INTO `sys_dict_item`
(`id`, `dict_id`, `item_text`, `item_value`, `description`, `sort_order`, `status`, `delete_flag`, `tenant_id`)
VALUES
('sys_depart_org_type_1', 'sys_depart_org_type', '公司', '1', '公司', 1, 1, 0, '0'),
('sys_depart_org_type_2', 'sys_depart_org_type', '分公司', '2', '分公司', 2, 1, 0, '0'),
('sys_depart_org_type_3', 'sys_depart_org_type', '子公司', '3', '子公司', 3, 1, 0, '0'),
('sys_depart_org_type_4', 'sys_depart_org_type', '组织机构', '4', '组织机构', 4, 1, 0, '0'),
('sys_depart_org_type_5', 'sys_depart_org_type', '部门', '5', '部门', 5, 1, 0, '0'),
('sys_depart_org_type_6', 'sys_depart_org_type', '子部门', '6', '子部门', 6, 1, 0, '0'),
('sys_depart_org_type_7', 'sys_depart_org_type', '组', '7', '组', 7, 1, 0, '0'),
('sys_depart_org_type_8', 'sys_depart_org_type', '岗位', '8', '岗位', 8, 1, 0, '0')
ON DUPLICATE KEY UPDATE
    `item_text` = VALUES(`item_text`),
    `item_value` = VALUES(`item_value`),
    `description` = VALUES(`description`),
    `sort_order` = VALUES(`sort_order`),
    `status` = VALUES(`status`),
    `delete_flag` = VALUES(`delete_flag`),
    `tenant_id` = VALUES(`tenant_id`);

CREATE TABLE `sys_files`
(
    `id`             varchar(64) NOT NULL COMMENT '主键id',
    `file_name`      varchar(1024) DEFAULT NULL COMMENT '文件名称',
    `url`            varchar(1024) DEFAULT NULL COMMENT '文件地址',
    `file_type`      varchar(64)   DEFAULT NULL COMMENT '文档类型（folder:文件夹 excel:excel doc:word ppt:ppt image:图片  archive:其他文档 video:视频 pdf:pdf）',
    `store_type`     varchar(64)   DEFAULT NULL COMMENT '文件上传类型(temp/本地上传(临时文件) manage/我的文档 tenant_shared/租户共享空间 depart_shared/部门共享空间 shared_view/共享给我个人整理 shared_by_me/我分享的 business_view/业务文档个人整理 business_module_view/业务模块虚拟目录 business_record_view/业务数据虚拟目录)',
    `parent_id`      varchar(64)   DEFAULT NULL COMMENT '父级id',
    `tenant_id`      varchar(64)   DEFAULT NULL COMMENT '租户id',
    `file_size`      double(18, 8) DEFAULT NULL COMMENT '文件大小（kb）',
    `iz_folder`      varchar(8)    DEFAULT NULL COMMENT '是否文件夹(1：是  0：否)',
    `iz_root_folder` varchar(8)    DEFAULT NULL COMMENT '是否为1级文件夹，允许为空 (1：是 )',
    `iz_star`        varchar(8)    DEFAULT NULL COMMENT '是否标星(1：是  0：否)',
    `star_time`      datetime      DEFAULT NULL COMMENT '收藏时间',
    `down_count`     int           DEFAULT NULL COMMENT '下载次数',
    `read_count`     int           DEFAULT NULL COMMENT '阅读次数',
    `share_url`      varchar(1024) DEFAULT NULL COMMENT '分享链接',
    `share_perms`    varchar(8)    DEFAULT NULL COMMENT '分享权限(1.关闭分享 8.允许所有联系人查看 8.允许任何人查看)',
    `enable_down`    varchar(8)    DEFAULT NULL COMMENT '是否允许下载(1：是  0：否)',
    `enable_updat`   varchar(8)    DEFAULT NULL COMMENT '是否允许修改(1：是  0：否)',
    `create_by`      varchar(64)   DEFAULT NULL COMMENT '创建人登录名称',
    `create_time`    datetime      DEFAULT NULL COMMENT '创建日期',
    `update_by`      varchar(64)   DEFAULT NULL COMMENT '更新人登录名称',
    `update_time`    datetime      DEFAULT NULL COMMENT '更新日期',
    `delete_flag`    int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`    datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`      varchar(64)   DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `index_tenant_id` (`tenant_id`) USING BTREE,
    KEY `idx_sf_tenant_parent_active_folder_time` (`tenant_id`, `parent_id`, `delete_flag`, `iz_folder`, `update_time`, `create_time`) USING BTREE,
    KEY `idx_sf_tenant_owner_active_parent` (`tenant_id`, `create_by`, `delete_flag`, `parent_id`) USING BTREE,
    KEY `idx_sf_tenant_owner_store_parent_active` (`tenant_id`, `create_by`, `store_type`, `parent_id`, `delete_flag`, `iz_folder`) USING BTREE,
    KEY `idx_sf_tenant_owner_star_time` (`tenant_id`, `create_by`, `iz_star`, `delete_flag`, `star_time`) USING BTREE
) ENGINE = InnoDB COMMENT ='知识库-文档管理';

CREATE TABLE `sys_file_version`
(
    `id`                  varchar(64) NOT NULL COMMENT '主键id',
    `file_id`             varchar(64) NOT NULL COMMENT '文件id，关联sys_files.id',
    `version_no`          int         NOT NULL COMMENT '文件内递增版本号',
    `version_type`        varchar(16)   DEFAULT 'final' COMMENT '版本类型(upload-上传初始版本 final-最终保存 restore-恢复生成)',
    `object_name`         varchar(1024) NOT NULL COMMENT '历史版本MinIO对象名',
    `changes_object_name` varchar(1024) DEFAULT NULL COMMENT 'ONLYOFFICE变更包对象名，预留原生历史回放',
    `file_name`           varchar(1024) DEFAULT NULL COMMENT '版本文件名',
    `file_type`           varchar(64)   DEFAULT NULL COMMENT '文件类型',
    `content_type`        varchar(255)  DEFAULT NULL COMMENT 'MIME类型',
    `file_size`           bigint        DEFAULT NULL COMMENT '文件大小(byte)',
    `checksum`            varchar(128)  DEFAULT NULL COMMENT '内容SHA-256校验值',
    `document_key`        varchar(255)  DEFAULT NULL COMMENT 'ONLYOFFICE document.key',
    `server_version`      varchar(64)   DEFAULT NULL COMMENT 'ONLYOFFICE serverVersion',
    `history_json`        mediumtext COMMENT 'ONLYOFFICE history原文',
    `editor_id`           varchar(64)   DEFAULT NULL COMMENT '编辑用户id',
    `editor_name`         varchar(64)   DEFAULT NULL COMMENT '编辑用户姓名',
    `remark`              varchar(1024) DEFAULT NULL COMMENT '版本备注',
    `tenant_id`           varchar(64)   DEFAULT NULL COMMENT '租户id',
    `create_by`           varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time`         datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`           varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time`         datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`         int           DEFAULT '0' COMMENT '删除标志，0-未删除，1-已删除',
    `delete_time`         datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`           varchar(64)   DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_sfv_tenant_file_version_active` (`tenant_id`, `file_id`, `version_no`, `delete_flag`) USING BTREE,
    KEY `idx_sfv_file_id` (`file_id`) USING BTREE,
    KEY `idx_sfv_tenant_file_version` (`tenant_id`, `file_id`, `version_no`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='文件历史版本';

CREATE TABLE `sys_file_acl`
(
    `id`          varchar(64) NOT NULL COMMENT '主键id',
    `file_id`     varchar(64)   DEFAULT NULL COMMENT '文件id',
    `target_type` varchar(16)   DEFAULT NULL COMMENT '授权目标类型(user/depart/role/tenant)',
    `target_id`   varchar(64)   DEFAULT NULL COMMENT '授权目标id',
    `permission`  varchar(16)   DEFAULT NULL COMMENT '权限(read/download/update/manage)',
    `expire_time` datetime      DEFAULT NULL COMMENT '过期时间',
    `tenant_id`   varchar(64)   DEFAULT NULL COMMENT '租户id',
    `create_by`   varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time` datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`   varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time` datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag` int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`   varchar(64)   DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_sfa_tenant_file_target_active` (`tenant_id`, `file_id`, `target_type`, `target_id`, `delete_flag`) USING BTREE,
    KEY `idx_sfa_file_id` (`file_id`) USING BTREE,
    KEY `idx_sfa_tenant_target` (`tenant_id`, `target_type`, `target_id`, `delete_flag`) USING BTREE,
    KEY `idx_sfa_tenant_file` (`tenant_id`, `file_id`, `delete_flag`) USING BTREE,
    KEY `idx_sfa_tenant_creator_active_file` (`tenant_id`, `create_by`, `delete_flag`, `file_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='文件访问授权';


CREATE TABLE `sys_permission`
(
    `id`                   varchar(64) NOT NULL COMMENT '主键id',
    `parent_id`            varchar(64)   DEFAULT NULL COMMENT '父id',
    `name`                 varchar(1024) DEFAULT NULL COMMENT '菜单标题',
    `url`                  varchar(1024) DEFAULT NULL COMMENT '路径',
    `component`            varchar(1024) DEFAULT NULL COMMENT '组件',
    `is_route`             tinyint(1)    DEFAULT '1' COMMENT '是否路由菜单: 0:不是  1:是（默认值1）',
    `component_name`       varchar(1024) DEFAULT NULL COMMENT '组件名字',
    `redirect`             varchar(1024) DEFAULT NULL COMMENT '一级菜单跳转地址',
    `menu_type`            int           DEFAULT NULL COMMENT '菜单类型(0:一级菜单; 1:子菜单; 2:按钮权限)',
    `perms`                varchar(1024) DEFAULT NULL COMMENT '菜单权限编码',
    `perms_type`           varchar(16)   DEFAULT '0' COMMENT '权限策略1显示8禁用',
    `sort_no`              int           DEFAULT NULL COMMENT '菜单排序',
    `always_show`          tinyint(1)    DEFAULT NULL COMMENT '聚合子路由: 1是0否',
    `icon`                 varchar(1024) DEFAULT NULL COMMENT '菜单图标',
    `is_leaf`              tinyint(1)    DEFAULT NULL COMMENT '是否叶子节点:    1是0否',
    `keep_alive`           tinyint(1)    DEFAULT NULL COMMENT '是否缓存该页面:    1:是   0:不是',
    `hidden`               int           DEFAULT '0' COMMENT '是否隐藏路由: 0否,1是',
    `hide_tab`             int           DEFAULT NULL COMMENT '是否隐藏tab: 0否,1是',
    `description`          varchar(1024) DEFAULT NULL COMMENT '描述',
    `create_by`            varchar(1024) DEFAULT NULL COMMENT '创建人',
    `create_time`          datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`            varchar(1024) DEFAULT NULL COMMENT '更新人',
    `update_time`          datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`          int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`          datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`            varchar(64)   DEFAULT NULL COMMENT '删除人',
    `rule_flag`            int           DEFAULT '0' COMMENT '是否添加数据权限1是0否',
    `status`               varchar(8)    DEFAULT NULL COMMENT '按钮权限状态(0无效1有效)',
    `internal_or_external` tinyint(1)    DEFAULT NULL COMMENT '外链菜单打开方式 0/内部打开 1/外部打开',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `index_menu_type` (`menu_type`) USING BTREE,
    KEY `index_menu_hidden` (`hidden`) USING BTREE,
    KEY `index_menu_status` (`status`) USING BTREE
) ENGINE = InnoDB COMMENT ='菜单权限表';


CREATE TABLE `sys_role`
(
    `id`          varchar(64) NOT NULL COMMENT '主键id',
    `role_name`   varchar(64)   DEFAULT NULL COMMENT '角色名称',
    `role_code`   varchar(64) NOT NULL COMMENT '角色编码',
    `description` varchar(1024) DEFAULT NULL COMMENT '描述',
    `create_by`   varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time` datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`   varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time` datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag` int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`   varchar(64)   DEFAULT NULL COMMENT '删除人',
    `tenant_id`   varchar(64)   DEFAULT '0' COMMENT '租户ID',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uniq_sys_role_tenant_role_code` (`tenant_id`, `role_code`) USING BTREE
) ENGINE = InnoDB COMMENT ='角色表';


CREATE TABLE `sys_role_permission`
(
    `id`            varchar(64) NOT NULL,
    `role_id`       varchar(64)   DEFAULT NULL COMMENT '角色id',
    `permission_id` varchar(64)   DEFAULT NULL COMMENT '权限id',
    `data_rule_ids` varchar(1024) DEFAULT NULL COMMENT '数据权限ids',
    `operate_date`  datetime      DEFAULT NULL COMMENT '操作时间',
    `operate_ip`    varchar(64)   DEFAULT NULL COMMENT '操作ip',
    `create_by`     varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time`   datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`     varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time`   datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`   int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`   datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`     varchar(64)   DEFAULT NULL COMMENT '删除人',
    `tenant_id`     varchar(64)   DEFAULT '0' COMMENT '租户ID',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_srp_role_per_id` (`role_id`, `permission_id`) USING BTREE,
    KEY `idx_srp_role_id` (`role_id`) USING BTREE,
    KEY `idx_srp_permission_id` (`permission_id`) USING BTREE,
    KEY `idx_srp_tenant_id` (`tenant_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='角色权限表';


CREATE TABLE `sys_tenant`
(
    `id`               varchar(64) NOT NULL COMMENT '租户编码',
    `name`             varchar(64)   DEFAULT NULL COMMENT '租户名称',
    `create_time`      datetime      DEFAULT NULL COMMENT '创建时间',
    `create_by`        varchar(64)   DEFAULT NULL COMMENT '创建人',
    `begin_date`       datetime      DEFAULT NULL COMMENT '开始时间',
    `end_date`         datetime      DEFAULT NULL COMMENT '结束时间',
    `status`           int           DEFAULT NULL COMMENT '状态 1正常 0冻结',
    `trade`            varchar(16)   DEFAULT NULL COMMENT '所属行业',
    `company_size`     varchar(16)   DEFAULT NULL COMMENT '公司规模',
    `company_address`  varchar(64)   DEFAULT NULL COMMENT '公司地址',
    `company_logo`     varchar(1024) DEFAULT NULL COMMENT '公司logo',
    `house_number`     varchar(16)   DEFAULT NULL COMMENT '门牌号',
    `work_place`       varchar(64)   DEFAULT NULL COMMENT '工作地点',
    `secondary_domain` varchar(64)   DEFAULT NULL COMMENT '二级域名',
    `login_bkgd_img`   varchar(1024) DEFAULT NULL COMMENT '登录背景图片',
    `position`         varchar(16)   DEFAULT NULL COMMENT '职级',
    `department`       varchar(16)   DEFAULT NULL COMMENT '部门',
    `update_by`        varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time`      datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`      int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`      datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`        varchar(64)   DEFAULT NULL COMMENT '删除人',
    `apply_status`     int           DEFAULT NULL COMMENT '允许申请管理员 1允许 0不允许',
    PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB COMMENT ='多租户信息表';


CREATE TABLE `sys_user`
(
    `id`              varchar(64) NOT NULL COMMENT '主键id',
    `username`        varchar(64)   DEFAULT NULL COMMENT '登录账号',
    `realname`        varchar(64)   DEFAULT NULL COMMENT '真实姓名',
    `password`        varchar(1024) DEFAULT NULL COMMENT '密码',
    `salt`            varchar(45)   DEFAULT NULL COMMENT 'md5密码盐',
    `avatar`          varchar(1024) DEFAULT NULL,
    `birthday`        datetime      DEFAULT NULL COMMENT '生日',
    `sex`             tinyint(1)    DEFAULT NULL COMMENT '性别(0-默认未知,1-男,8-女)',
    `email`           varchar(45)   DEFAULT NULL COMMENT '电子邮件',
    `phone`           varchar(45)   DEFAULT NULL COMMENT '电话',
    `status`          tinyint(1)    DEFAULT NULL COMMENT '性别(1-正常,8-冻结)',
    `work_no`         varchar(64)   DEFAULT NULL COMMENT '工号，唯一键',
    `post`            varchar(64)   DEFAULT NULL COMMENT '职务，关联职务表',
    `telephone`       varchar(45)   DEFAULT NULL COMMENT '座机号',
    `id_card`         varchar(64)   DEFAULT NULL COMMENT '身份证号',
    `create_by`       varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time`     datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`       varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time`     datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`     int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`     datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`       varchar(64)   DEFAULT NULL COMMENT '删除人',
    `user_identity`   tinyint(1)    DEFAULT NULL COMMENT '身份（1普通成员 8上级）',
    `depart_ids`      varchar(1024) DEFAULT NULL COMMENT '负责部门',
    `client_id`       varchar(64)   DEFAULT NULL COMMENT '设备ID',
    `login_tenant_id` varchar(64)           DEFAULT NULL COMMENT '上次登录选择租户ID',
    `bpm_status`      varchar(8)    DEFAULT NULL COMMENT '流程入职离职状态',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uniq_sys_user_work_no` (`work_no`) USING BTREE,
    UNIQUE KEY `uniq_sys_user_username` (`username`) USING BTREE,
    UNIQUE KEY `uniq_sys_user_phone` (`phone`) USING BTREE,
    UNIQUE KEY `uniq_sys_user_email` (`email`) USING BTREE,
    KEY `idx_su_status` (`status`) USING BTREE
) ENGINE = InnoDB COMMENT ='用户表';


CREATE TABLE `sys_user_depart`
(
    `ID`                  varchar(64) NOT NULL COMMENT 'id',
    `user_id`             varchar(64) DEFAULT NULL COMMENT '用户id',
    `dep_id`              varchar(64) DEFAULT NULL COMMENT '部门id',
    `primary_depart_flag` tinyint(1)  NOT NULL DEFAULT '0' COMMENT '是否主部门：0-否，1-是',
    `depart_leader_flag`  tinyint(1)  NOT NULL DEFAULT '0' COMMENT '是否部门负责人：0-否，1-是',
    `supervisor_user_id`  varchar(64) DEFAULT NULL COMMENT '直属上级用户ID，按当前部门维度维护',
    `create_by`           varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time`         datetime    DEFAULT NULL COMMENT '创建时间',
    `update_by`           varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time`         datetime    DEFAULT NULL COMMENT '更新时间',
    `delete_flag`         int         DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`         datetime    DEFAULT NULL COMMENT '删除时间',
    `delete_by`           varchar(64) DEFAULT NULL COMMENT '删除人',
    `tenant_id`           varchar(64) DEFAULT '0' COMMENT '租户ID',
    PRIMARY KEY (`ID`) USING BTREE,
    UNIQUE KEY `uk_sud_tenant_user_dep_active` (`tenant_id`, `user_id`, `dep_id`, `delete_flag`) USING BTREE,
    KEY `idx_sud_user_id` (`user_id`) USING BTREE,
    KEY `idx_sud_dep_id` (`dep_id`) USING BTREE,
    KEY `idx_sud_user_dep_id` (`user_id`, `dep_id`) USING BTREE,
    KEY `idx_sud_tenant_user_primary` (`tenant_id`, `user_id`, `primary_depart_flag`, `delete_flag`) USING BTREE,
    KEY `idx_sud_tenant_dep_leader` (`tenant_id`, `dep_id`, `depart_leader_flag`, `delete_flag`) USING BTREE,
    KEY `idx_sud_tenant_supervisor` (`tenant_id`, `supervisor_user_id`, `delete_flag`) USING BTREE,
    KEY `idx_sud_tenant_id` (`tenant_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='用户部门表';


CREATE TABLE `sys_user_role`
(
    `id`          varchar(64) NOT NULL COMMENT '主键id',
    `user_id`     varchar(64) DEFAULT NULL COMMENT '用户id',
    `role_id`     varchar(64) DEFAULT NULL COMMENT '角色id',
    `tenant_id`   varchar(64) DEFAULT '0' COMMENT '租户ID',
    `create_by`   varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime    DEFAULT NULL COMMENT '创建时间',
    `update_by`   varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime    DEFAULT NULL COMMENT '更新时间',
    `delete_flag` int         DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime    DEFAULT NULL COMMENT '删除时间',
    `delete_by`   varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_sur_user_id` (`user_id`) USING BTREE,
    KEY `idx_sur_role_id` (`role_id`) USING BTREE,
    KEY `idx_sur_user_role_id` (`user_id`, `role_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='用户角色表';


CREATE TABLE `sys_user_tenant`
(
    `id`          varchar(64) NOT NULL COMMENT '主键id',
    `user_id`     varchar(64) DEFAULT NULL COMMENT '用户id',
    `tenant_id`   varchar(64) DEFAULT NULL COMMENT '租户id',
    `status`      varchar(8)  DEFAULT NULL COMMENT '状态(1 正常 8 离职 8 待审核 4 审核未通过)',
    `create_by`   varchar(64) DEFAULT NULL COMMENT '创建人登录名称',
    `create_time` datetime    DEFAULT NULL COMMENT '创建日期',
    `update_by`   varchar(64) DEFAULT NULL COMMENT '更新人登录名称',
    `update_time` datetime    DEFAULT NULL COMMENT '更新日期',
    `delete_flag` int         DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime    DEFAULT NULL COMMENT '删除时间',
    `delete_by`   varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uniq_sut_user_rel_tenant` (`user_id`, `tenant_id`) USING BTREE,
    KEY `idx_sut_user_id` (`user_id`) USING BTREE,
    KEY `idx_sut_tenant_id` (`tenant_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='用户租户关系表';


CREATE TABLE `sys_log`
(
    `id`            varchar(64) NOT NULL COMMENT '主键id',
    `tenant_id`     varchar(64)   DEFAULT '0' COMMENT '租户ID',
    `log_type`      int           DEFAULT NULL COMMENT '日志类型（1登录日志，8操作日志）',
    `log_content`   varchar(1024) DEFAULT NULL COMMENT '日志内容',
    `operate_type`  int           DEFAULT NULL COMMENT '操作类型',
    `userid`        varchar(64)   DEFAULT NULL COMMENT '操作用户账号',
    `username`      varchar(64)   DEFAULT NULL COMMENT '操作用户名称',
    `ip`            varchar(64)   DEFAULT NULL COMMENT 'IP',
    `method`        varchar(1024) DEFAULT NULL COMMENT '请求java方法',
    `request_url`   varchar(1024) DEFAULT NULL COMMENT '请求路径',
    `request_param` text          DEFAULT NULL COMMENT '请求参数',
    `request_type`  varchar(64)   DEFAULT NULL COMMENT '请求类型',
    `cost_time`     bigint        DEFAULT NULL COMMENT '耗时(ms)',
    `client_type`   varchar(64)   DEFAULT NULL COMMENT '客户端',
    `create_by`     varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time`   datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`     varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time`   datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`   int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`   datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`     varchar(64)   DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_sl_log_type` (`log_type`) USING BTREE,
    KEY `idx_sl_operate_type` (`operate_type`) USING BTREE,
    KEY `idx_sl_userid` (`userid`) USING BTREE,
    KEY `idx_sl_tenant_id` (`tenant_id`) USING BTREE,
    KEY `idx_sl_tenant_type_time` (`tenant_id`, `log_type`, `create_time`) USING BTREE,
    KEY `idx_sl_tenant_user_time` (`tenant_id`, `userid`, `create_time`) USING BTREE,
    KEY `idx_sl_create_time` (`create_time`) USING BTREE
) ENGINE = InnoDB COMMENT ='系统日志表';

CREATE TABLE `sys_file_relation`
(
    `id`            varchar(64) NOT NULL COMMENT '主键id',
    `file_id`       varchar(64)   DEFAULT NULL COMMENT '文件id',
    `biz_type`      varchar(64)   DEFAULT NULL COMMENT '业务类型',
    `biz_id`        varchar(64)   DEFAULT NULL COMMENT '业务id',
    `biz_purpose`   varchar(32)   DEFAULT NULL COMMENT '业务文件用途；case办案材料work_record；结案：closure_fee_receipt收费凭证、closure_main_material主要材料、closure_result_document结果文书、closure_report报告、closure_form呈批表、closure_other其他',
    `file_no`       varchar(13)   DEFAULT NULL COMMENT '案件文件只读编号：HT合同/JA结案/FJ其他+案件流水号+三位序号，非案件关联为空',
    `relation_type` int           DEFAULT NULL COMMENT '关系类型：1-附件 2-共享给我个人整理 3-业务文档个人整理 4-部门共享空间根目录',
    `sort_order`    int           DEFAULT NULL COMMENT '排序',
    `tenant_id`     varchar(64)   DEFAULT NULL COMMENT '租户id',
    `create_by`     varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time`   datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`     varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time`   datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`   int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`   datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`     varchar(64)   DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_sfr_file_id` (`file_id`) USING BTREE,
    UNIQUE KEY `uk_sfr_tenant_file_no` (`tenant_id`, `file_no`) USING BTREE,
    KEY `idx_sfr_biz_type_biz_id` (`biz_type`, `biz_id`) USING BTREE,
    KEY `idx_sfr_tenant_id` (`tenant_id`) USING BTREE,
    KEY `idx_sfr_tenant_biz` (`tenant_id`, `biz_type`, `biz_id`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='文件业务关联';


CREATE TABLE `home_workbench_card`
(
    `id`                       varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`                varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `card_code`                varchar(64)  NOT NULL COMMENT '卡片编码，同一租户有效数据内唯一',
    `card_name`                varchar(100) NOT NULL COMMENT '卡片名称',
    `component_key`            varchar(100) NOT NULL COMMENT '前端预置卡片组件标识',
    `permission_code`          varchar(128) DEFAULT NULL COMMENT '卡片权限码，可为空；为空时拥有工作台访问权的用户默认可见',
    `status`                   varchar(20)  NOT NULL DEFAULT 'enabled' COMMENT '状态：enabled-启用，disabled-禁用',
    `default_visible`          tinyint(1)   NOT NULL DEFAULT '1' COMMENT '默认是否展示：0-否，1-是',
    `default_sort`             int          DEFAULT '0' COMMENT '默认排序',
    `default_size`             varchar(20)  NOT NULL DEFAULT 'medium' COMMENT '默认尺寸：small-小卡片，medium-中卡片，large-大卡片，full-通栏卡片',
    `default_refresh_interval` int          DEFAULT NULL COMMENT '默认刷新间隔，单位秒',
    `config_json`              json         DEFAULT NULL COMMENT '卡片扩展配置JSON，只保存展示参数',
    `remark`                   varchar(500) DEFAULT NULL COMMENT '备注',
    `create_by`                varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`              datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`                varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`              datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`              int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`              datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`                varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_home_wc_tenant_code_active` (`tenant_id`, `card_code`, `delete_flag`) USING BTREE,
    KEY `idx_home_wc_tenant_status_sort` (`tenant_id`, `status`, `delete_flag`, `default_sort`) USING BTREE,
    KEY `idx_home_wc_component_key` (`component_key`) USING BTREE
) ENGINE = InnoDB COMMENT ='工作台-卡片配置表';


CREATE TABLE `home_workbench_user_card`
(
    `id`          varchar(64) NOT NULL COMMENT '主键id',
    `tenant_id`   varchar(64) DEFAULT '0' COMMENT '租户ID',
    `user_id`     varchar(64) NOT NULL COMMENT '用户ID',
    `card_code`   varchar(64) NOT NULL COMMENT '卡片编码，对应home_workbench_card.card_code',
    `visible`     tinyint(1)  NOT NULL DEFAULT '1' COMMENT '当前用户是否显示：0-否，1-是',
    `sort_no`     int         DEFAULT '0' COMMENT '当前用户内部排序，由栅格位置派生',
    `size`        varchar(20) NOT NULL DEFAULT 'medium' COMMENT '当前用户尺寸：small-小卡片，medium-中卡片，large-大卡片，full-通栏卡片',
    `grid_x`      int         DEFAULT NULL COMMENT '当前用户栅格横向位置，从0开始',
    `grid_y`      int         DEFAULT NULL COMMENT '当前用户栅格纵向位置，从0开始',
    `grid_w`      int         DEFAULT NULL COMMENT '当前用户栅格宽度，按12列栅格计',
    `grid_h`      int         DEFAULT NULL COMMENT '当前用户栅格高度，按行高单位计',
    `config_json` json        DEFAULT NULL COMMENT '用户级扩展配置JSON',
    `create_by`   varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time` datetime    DEFAULT NULL COMMENT '创建时间',
    `update_by`   varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time` datetime    DEFAULT NULL COMMENT '更新时间',
    `delete_flag` int         DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time` datetime    DEFAULT NULL COMMENT '删除时间',
    `delete_by`   varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_home_wuc_tenant_user_card_active` (`tenant_id`, `user_id`, `card_code`, `delete_flag`) USING BTREE,
    KEY `idx_home_wuc_tenant_user_sort` (`tenant_id`, `user_id`, `delete_flag`, `sort_no`) USING BTREE,
    KEY `idx_home_wuc_tenant_user_grid` (`tenant_id`, `user_id`, `delete_flag`, `grid_y`, `grid_x`) USING BTREE
) ENGINE = InnoDB COMMENT ='工作台-用户卡片布局表';


CREATE TABLE `home_workbench_quick_entry`
(
    `id`              varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`       varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `owner_type`      varchar(20)  NOT NULL COMMENT '归属类型：system-系统默认入口，user-用户个人入口',
    `owner_user_id`   varchar(64)  NOT NULL DEFAULT 'system' COMMENT '归属用户ID；系统默认入口固定为system，用户个人入口为用户ID',
    `entry_code`      varchar(64)  NOT NULL COMMENT '入口编码，同一租户同一归属范围有效数据内唯一',
    `entry_name`      varchar(100) NOT NULL COMMENT '入口名称',
    `entry_type`      varchar(20)  NOT NULL COMMENT '入口类型：menu-内部菜单，link-外部链接',
    `menu_id`         varchar(64)  DEFAULT NULL COMMENT '菜单ID，对应sys_permission.id',
    `path`            varchar(512) DEFAULT NULL COMMENT '内部菜单路由或外部链接地址',
    `permission_code` varchar(128) DEFAULT NULL COMMENT '入口权限码，可为空',
    `icon`            varchar(128) DEFAULT NULL COMMENT '入口图标',
    `sort_no`         int          DEFAULT '0' COMMENT '排序',
    `status`          varchar(20)  NOT NULL DEFAULT 'enabled' COMMENT '状态：enabled-启用，disabled-禁用',
    `config_json`     json         DEFAULT NULL COMMENT '扩展配置JSON',
    `create_by`       varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`     datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`       varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`     datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`     int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`     datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`       varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_home_wqe_tenant_owner_code_active` (`tenant_id`, `owner_type`, `owner_user_id`, `entry_code`, `delete_flag`) USING BTREE,
    KEY `idx_home_wqe_tenant_owner_sort` (`tenant_id`, `owner_type`, `owner_user_id`, `status`, `delete_flag`, `sort_no`) USING BTREE,
    KEY `idx_home_wqe_menu_id` (`menu_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='工作台-快捷入口表';


CREATE TABLE `wf_process_category`
(
    `id`            varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`     varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `parent_id`     varchar(64)  DEFAULT NULL COMMENT '父分类ID',
    `category_code` varchar(64)  NOT NULL COMMENT '分类编码',
    `category_name` varchar(100) NOT NULL COMMENT '分类名称',
    `sort_order`    int          DEFAULT '0' COMMENT '排序',
    `status`        varchar(20)  NOT NULL DEFAULT 'enabled' COMMENT '状态：enabled-启用，disabled-禁用',
    `remark`        varchar(500) DEFAULT NULL COMMENT '备注',
    `create_by`     varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`   datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`     varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`   datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`   int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`   datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`     varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wfpc_tenant_code_active` (`tenant_id`, `category_code`, `delete_flag`) USING BTREE,
    KEY `idx_wfpc_tenant_parent_sort` (`tenant_id`, `parent_id`, `delete_flag`, `sort_order`) USING BTREE,
    KEY `idx_wfpc_tenant_status` (`tenant_id`, `status`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-流程分类表';


CREATE TABLE `wf_form_definition`
(
    `id`             varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`      varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `category_id`    varchar(64)  DEFAULT NULL COMMENT '所属流程分类ID',
    `form_key`       varchar(64)  NOT NULL COMMENT '表单编码',
    `form_name`      varchar(100) NOT NULL COMMENT '表单名称',
    `version`        int          NOT NULL COMMENT '表单版本号',
    `schema_json`    json         DEFAULT NULL COMMENT 'FormCreate规则JSON',
    `option_json`    json         DEFAULT NULL COMMENT 'FormCreate选项JSON',
    `status`         varchar(20)  NOT NULL DEFAULT 'draft' COMMENT '状态：draft-草稿，published-已发布，disabled-已禁用',
    `published_time` datetime     DEFAULT NULL COMMENT '发布时间',
    `remark`         varchar(500) DEFAULT NULL COMMENT '备注',
    `create_by`      varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`    datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`      varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`    datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`    int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`    datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`      varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_wffd_tenant_key_version` (`tenant_id`, `form_key`, `version`, `delete_flag`) USING BTREE,
    KEY `idx_wffd_tenant_category_status` (`tenant_id`, `category_id`, `status`, `delete_flag`) USING BTREE,
    KEY `idx_wffd_tenant_key_status` (`tenant_id`, `form_key`, `status`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-表单定义版本表';


CREATE TABLE `wf_form_instance`
(
    `id`                        varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`                 varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_instance_id`       varchar(64)  DEFAULT NULL COMMENT '审批实例ID，发起后写入',
    `form_definition_id`        varchar(64)  NOT NULL COMMENT '表单定义版本ID',
    `form_key`                  varchar(64)  NOT NULL COMMENT '表单编码快照',
    `form_name`                 varchar(100) NOT NULL COMMENT '表单名称快照',
    `form_version`              int          NOT NULL COMMENT '表单版本号快照',
    `form_data_json`            json         DEFAULT NULL COMMENT '当前表单数据JSON',
    `form_schema_snapshot_json` json         DEFAULT NULL COMMENT '发起时FormCreate规则快照JSON',
    `form_option_snapshot_json` json         DEFAULT NULL COMMENT '发起时FormCreate选项快照JSON',
    `status`                    varchar(20)  NOT NULL DEFAULT 'active' COMMENT '状态：draft-草稿，active-生效，archived-归档',
    `submitted_time`            datetime     DEFAULT NULL COMMENT '提交时间',
    `create_by`                 varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`               datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`                 varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`               datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`               int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`               datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`                 varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wffi_tenant_process_active` (`tenant_id`, `process_instance_id`, `delete_flag`) USING BTREE,
    KEY `idx_wffi_tenant_form_status` (`tenant_id`, `form_definition_id`, `status`, `delete_flag`) USING BTREE,
    KEY `idx_wffi_tenant_key_version` (`tenant_id`, `form_key`, `form_version`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-表单实例表';


CREATE TABLE `wf_process_model`
(
    `id`                             varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`                      varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `category_id`                    varchar(64)  DEFAULT NULL COMMENT '流程分类ID',
    `form_definition_id`             varchar(64)  NOT NULL COMMENT '绑定表单定义版本ID',
    `process_key`                    varchar(64)  NOT NULL COMMENT '流程编码',
    `process_name`                   varchar(100) NOT NULL COMMENT '流程名称',
    `version`                        int          NOT NULL COMMENT '流程模型版本号',
    `designer_type`                  varchar(20)  NOT NULL COMMENT '设计器类型：simple-简单设计器，bpmn-BPMN设计器',
    `node_json`                      json         DEFAULT NULL COMMENT '简单设计器节点JSON',
    `bpmn_xml`                       longtext     DEFAULT NULL COMMENT 'BPMN XML，发布时必须存在',
    `bpmn_security_status`           varchar(20)  DEFAULT NULL COMMENT 'BPMN安全校验状态：passed-通过，failed-失败',
    `bpmn_security_message`          varchar(1000) DEFAULT NULL COMMENT 'BPMN安全校验摘要',
    `status`                         varchar(20)  NOT NULL DEFAULT 'draft' COMMENT '状态：draft-草稿，published-已发布，disabled-已禁用',
    `start_scope_type`               varchar(20)  NOT NULL DEFAULT 'all' COMMENT '发起范围：all-当前租户全部用户，specified-指定范围',
    `flowable_deployment_id`         varchar(128) DEFAULT NULL COMMENT 'Flowable部署ID',
    `flowable_process_definition_id` varchar(128) DEFAULT NULL COMMENT 'Flowable流程定义ID',
    `published_time`                 datetime     DEFAULT NULL COMMENT '发布时间',
    `remark`                         varchar(500) DEFAULT NULL COMMENT '备注',
    `create_by`                      varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`                    datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`                      varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`                    datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`                    int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`                    datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`                      varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_wfpm_tenant_key_version` (`tenant_id`, `process_key`, `version`, `delete_flag`) USING BTREE,
    KEY `idx_wfpm_tenant_category_status` (`tenant_id`, `category_id`, `status`, `delete_flag`) USING BTREE,
    KEY `idx_wfpm_tenant_form_status` (`tenant_id`, `form_definition_id`, `status`, `delete_flag`) USING BTREE,
    KEY `idx_wfpm_flowable_definition` (`flowable_process_definition_id`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-流程模型版本表';


CREATE TABLE `wf_process_start_permission`
(
    `id`               varchar(64) NOT NULL COMMENT '主键id',
    `tenant_id`        varchar(64) DEFAULT '0' COMMENT '租户ID',
    `process_model_id` varchar(64) NOT NULL COMMENT '流程模型版本ID',
    `target_type`      varchar(32) NOT NULL COMMENT '授权目标类型：user-用户，role-角色，depart-部门，tenant-租户',
    `target_id`        varchar(64) NOT NULL COMMENT '授权目标ID，target_type为tenant时使用租户ID',
    `status`           varchar(20) NOT NULL DEFAULT 'enabled' COMMENT '状态：enabled-启用，disabled-禁用',
    `create_by`        varchar(64) DEFAULT NULL COMMENT '创建人',
    `create_time`      datetime    DEFAULT NULL COMMENT '创建时间',
    `update_by`        varchar(64) DEFAULT NULL COMMENT '更新人',
    `update_time`      datetime    DEFAULT NULL COMMENT '更新时间',
    `delete_flag`      int         DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`      datetime    DEFAULT NULL COMMENT '删除时间',
    `delete_by`        varchar(64) DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wfpsp_tenant_model_target_active` (`tenant_id`, `process_model_id`, `target_type`, `target_id`, `delete_flag`) USING BTREE,
    KEY `idx_wfpsp_tenant_target_status` (`tenant_id`, `target_type`, `target_id`, `status`, `delete_flag`) USING BTREE,
    KEY `idx_wfpsp_tenant_model_status` (`tenant_id`, `process_model_id`, `status`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-流程发起权限表';


CREATE TABLE `wf_process_node_config`
(
    `id`               varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`        varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_model_id` varchar(64)  NOT NULL COMMENT '流程模型版本ID',
    `node_id`          varchar(100) NOT NULL COMMENT '节点ID，对应BPMN taskDefinitionKey',
    `node_name`        varchar(100) NOT NULL COMMENT '节点名称',
    `node_type`        varchar(20)  NOT NULL COMMENT '节点类型：start-开始，approver-审批，gateway-网关，end-结束',
    `assignee_type`    varchar(32)  DEFAULT NULL COMMENT '审批人类型：user-用户，role-角色，depart_leader-部门负责人，depart_role-部门岗位，starter_supervisor-发起人直属上级，starter_select-审批人自选，starter-发起人',
    `assignee_json`    json         DEFAULT NULL COMMENT '审批人配置JSON',
    `approval_mode`    varchar(20)  NOT NULL DEFAULT 'single' COMMENT '办理策略：single-单人审批，countersign-并行会签，orsign-或签',
    `assignee_resolve_mode` varchar(20) NOT NULL DEFAULT 'select' COMMENT '执行人确定方式：all-发送给全部解析人员，select-由上一步办理人选择',
    `reject_policy`    varchar(32)  NOT NULL DEFAULT 'terminate' COMMENT '不通过策略：terminate-终止流程',
    `branch_json`      json         DEFAULT NULL COMMENT '条件分支配置JSON',
    `cc_json`          json         DEFAULT NULL COMMENT '抄送配置JSON',
    `timeout_json`     json         DEFAULT NULL COMMENT '超时提醒配置JSON',
    `attachment_json`  json         DEFAULT NULL COMMENT '附件权限配置JSON',
    `allow_transfer`   tinyint(1)   NOT NULL DEFAULT '0' COMMENT '是否允许转办：0-否，1-是',
    `allow_add_sign`   tinyint(1)   NOT NULL DEFAULT '0' COMMENT '是否允许加签：0-否，1-是',
    `allow_return`     tinyint(1)   NOT NULL DEFAULT '0' COMMENT '是否允许退回：0-否，1-是',
    `sort_order`       int          DEFAULT '0' COMMENT '节点顺序',
    `create_by`        varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`      datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`        varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`      datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`      int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`      datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`        varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wfpnc_tenant_model_node_active` (`tenant_id`, `process_model_id`, `node_id`, `delete_flag`) USING BTREE,
    KEY `idx_wfpnc_tenant_model_sort` (`tenant_id`, `process_model_id`, `delete_flag`, `sort_order`) USING BTREE,
    KEY `idx_wfpnc_tenant_model_mode` (`tenant_id`, `process_model_id`, `approval_mode`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-流程节点配置表';


CREATE TABLE `wf_field_permission`
(
    `id`               varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`        varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_model_id` varchar(64)  NOT NULL COMMENT '流程模型版本ID',
    `node_id`          varchar(100) NOT NULL COMMENT '节点ID，发起环节使用虚拟节点start',
    `field_key`        varchar(100) NOT NULL COMMENT 'FormCreate字段field',
    `permission`       varchar(20)  NOT NULL COMMENT '字段权限：hidden-隐藏，readonly-只读，editable-可编辑',
    `required_flag`    tinyint(1)   NOT NULL DEFAULT '0' COMMENT '当前节点是否必填：0-否，1-是',
    `create_by`        varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`      datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`        varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`      datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`      int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`      datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`        varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wffp_tenant_model_node_field_active` (`tenant_id`, `process_model_id`, `node_id`, `field_key`, `delete_flag`) USING BTREE,
    KEY `idx_wffp_tenant_model_node` (`tenant_id`, `process_model_id`, `node_id`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-节点字段权限表';


CREATE TABLE `wf_process_instance`
(
    `id`                             varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`                      varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_model_id`               varchar(64)  NOT NULL COMMENT '流程模型版本ID',
    `form_instance_id`               varchar(64)  NOT NULL COMMENT '表单实例ID',
    `flowable_process_instance_id`   varchar(128) DEFAULT NULL COMMENT 'Flowable流程实例ID，启动Flowable成功后回填',
    `flowable_process_definition_id` varchar(128) NOT NULL COMMENT 'Flowable流程定义ID',
    `form_definition_id`             varchar(64)  NOT NULL COMMENT '表单定义版本ID',
    `instance_no`                    varchar(64)  NOT NULL COMMENT '审批编号',
    `instance_title`                 varchar(200) NOT NULL COMMENT '实例标题',
    `business_key`                   varchar(64)  NOT NULL COMMENT '业务key，一期使用实例ID',
    `starter_user_id`                varchar(64)  NOT NULL COMMENT '发起人用户ID',
    `starter_username`               varchar(64)  DEFAULT NULL COMMENT '发起人账号',
    `starter_realname`               varchar(100) DEFAULT NULL COMMENT '发起人姓名',
    `status`                         varchar(20)  NOT NULL DEFAULT 'running' COMMENT '状态：draft-草稿待提交，running-流转中，approved-已通过，rejected-不通过，withdrawn-已撤回，terminated-已终止',
    `start_time`                     datetime     NOT NULL COMMENT '发起时间',
    `end_time`                       datetime     DEFAULT NULL COMMENT '结束时间',
    `current_task_names`             varchar(500) DEFAULT NULL COMMENT '当前节点名称摘要',
    `current_assignee_names`         varchar(500) DEFAULT NULL COMMENT '当前处理人姓名摘要',
    `create_by`                      varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`                    datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`                      varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`                    datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`                    int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`                    datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`                      varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wfpi_tenant_instance_no_active` (`tenant_id`, `instance_no`, `delete_flag`) USING BTREE,
    UNIQUE KEY `uk_wfpi_tenant_flowable_instance_active` (`tenant_id`, `flowable_process_instance_id`, `delete_flag`) USING BTREE,
    UNIQUE KEY `uk_wfpi_tenant_form_instance_active` (`tenant_id`, `form_instance_id`, `delete_flag`) USING BTREE,
    KEY `idx_wfpi_tenant_starter_status_time` (`tenant_id`, `starter_user_id`, `status`, `delete_flag`, `start_time`) USING BTREE,
    KEY `idx_wfpi_tenant_model_status_time` (`tenant_id`, `process_model_id`, `status`, `delete_flag`, `start_time`) USING BTREE,
    KEY `idx_wfpi_tenant_business_key` (`tenant_id`, `business_key`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-流程实例扩展表';


CREATE TABLE `wf_task`
(
    `id`                  varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`           varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_instance_id` varchar(64)  NOT NULL COMMENT '审批实例ID',
    `parent_task_id`      varchar(64)  DEFAULT NULL COMMENT '父任务扩展ID，转办/加签任务关联原任务',
    `flowable_task_id`    varchar(128) NOT NULL COMMENT 'Flowable任务ID；发起草稿待办使用draft:{task_id}本地标识',
    `node_id`             varchar(100) NOT NULL COMMENT '节点ID',
    `task_name`           varchar(100) NOT NULL COMMENT '任务名称',
    `task_type`           varchar(20)  NOT NULL DEFAULT 'normal' COMMENT '任务类型：start_draft-发起草稿待提交，normal-普通，transfer-转办，add_sign-加签，countersign-会签，orsign-或签',
    `approval_mode`       varchar(20)  NOT NULL DEFAULT 'single' COMMENT '任务所属节点办理策略：single-单人审批，countersign-并行会签，orsign-或签',
    `task_group_id`       varchar(64)  DEFAULT NULL COMMENT '同一节点同一批会签/或签任务组ID',
    `group_total`         int          DEFAULT NULL COMMENT '同组任务总数',
    `group_completed`     int          DEFAULT NULL COMMENT '同组已完成数，冗余摘要',
    `owner_user_id`       varchar(64)  DEFAULT NULL COMMENT '原处理人用户ID，转办/加签时记录',
    `owner_username`      varchar(64)  DEFAULT NULL COMMENT '原处理人账号',
    `owner_realname`      varchar(100) DEFAULT NULL COMMENT '原处理人姓名',
    `assignee_user_id`    varchar(64)  DEFAULT NULL COMMENT '当前处理人用户ID，候选任务提交时自动写入',
    `assignee_username`   varchar(64)  DEFAULT NULL COMMENT '当前处理人账号',
    `assignee_realname`   varchar(100) DEFAULT NULL COMMENT '当前处理人姓名',
    `status`              varchar(20)  NOT NULL DEFAULT 'todo' COMMENT '状态：todo-待办，done-已办，transferred-已转办，returned-已退回，canceled-已取消，withdrawn-因撤回取消',
    `due_time`            datetime     DEFAULT NULL COMMENT '超时截止时间',
    `last_remind_time`    datetime     DEFAULT NULL COMMENT '最近一次超时提醒时间',
    `remind_count`        int          NOT NULL DEFAULT '0' COMMENT '已超时提醒次数',
    `claim_time`          datetime     DEFAULT NULL COMMENT '自动认领时间',
    `complete_time`       datetime     DEFAULT NULL COMMENT '完成时间',
    `create_by`           varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`         datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`           varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`         datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`         int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`         datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`           varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wft_tenant_flowable_task_active` (`tenant_id`, `flowable_task_id`, `delete_flag`) USING BTREE,
    KEY `idx_wft_tenant_assignee_status_time` (`tenant_id`, `assignee_user_id`, `status`, `delete_flag`, `create_time`) USING BTREE,
    KEY `idx_wft_tenant_instance_status` (`tenant_id`, `process_instance_id`, `status`, `delete_flag`) USING BTREE,
    KEY `idx_wft_tenant_assignee_status_complete` (`tenant_id`, `assignee_user_id`, `status`, `delete_flag`, `complete_time`, `update_time`, `create_time`) USING BTREE,
    KEY `idx_wft_tenant_instance_status_complete` (`tenant_id`, `process_instance_id`, `status`, `delete_flag`, `complete_time`, `update_time`, `create_time`) USING BTREE,
    KEY `idx_wft_tenant_node_status` (`tenant_id`, `node_id`, `status`, `delete_flag`) USING BTREE,
    KEY `idx_wft_tenant_parent_task` (`tenant_id`, `parent_task_id`, `delete_flag`) USING BTREE,
    KEY `idx_wft_tenant_group_status` (`tenant_id`, `task_group_id`, `status`, `delete_flag`) USING BTREE,
    KEY `idx_wft_tenant_due_status` (`tenant_id`, `status`, `due_time`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-任务扩展表';


CREATE TABLE `wf_process_instance_assignee`
(
    `id`                  varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`           varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_instance_id` varchar(64)  NOT NULL COMMENT '审批实例ID',
    `process_model_id`    varchar(64)  NOT NULL COMMENT '流程模型版本ID',
    `node_id`             varchar(100) NOT NULL COMMENT '节点ID',
    `node_name`           varchar(100) NOT NULL COMMENT '节点名称',
    `assignee_type`       varchar(32)  NOT NULL COMMENT '审批人类型快照：role-角色，depart_role-部门岗位等',
    `assignee_user_id`    varchar(64)  NOT NULL COMMENT '发起时选定的审批人用户ID',
    `assignee_username`   varchar(64)  DEFAULT NULL COMMENT '发起时选定的审批人账号',
    `assignee_realname`   varchar(100) DEFAULT NULL COMMENT '发起时选定的审批人姓名',
    `source_type`         varchar(32)  DEFAULT NULL COMMENT '来源类型：role-角色，depart_role-部门岗位等',
    `source_id`           varchar(64)  DEFAULT NULL COMMENT '来源ID，角色或部门岗位ID',
    `select_type`         varchar(20)  NOT NULL DEFAULT 'single' COMMENT '选择方式：single-单选，multiple-多选预留',
    `status`              varchar(20)  NOT NULL DEFAULT 'active' COMMENT '状态：active-有效，canceled-已取消',
    `create_by`           varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`         datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`           varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`         datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`         int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`         datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`           varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wfpia_tenant_instance_node_user_active` (`tenant_id`, `process_instance_id`, `node_id`, `assignee_user_id`, `delete_flag`) USING BTREE,
    KEY `idx_wfpia_tenant_instance_node` (`tenant_id`, `process_instance_id`, `node_id`, `status`, `delete_flag`) USING BTREE,
    KEY `idx_wfpia_tenant_model_node` (`tenant_id`, `process_model_id`, `node_id`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-流程实例节点审批人快照表';


CREATE TABLE `wf_task_candidate`
(
    `id`                 varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`          varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `task_id`            varchar(64)  NOT NULL COMMENT '任务扩展ID',
    `flowable_task_id`   varchar(128) NOT NULL COMMENT 'Flowable任务ID',
    `candidate_user_id`  varchar(64)  NOT NULL COMMENT '候选处理人用户ID',
    `candidate_username` varchar(64)  DEFAULT NULL COMMENT '候选处理人账号',
    `candidate_realname` varchar(100) DEFAULT NULL COMMENT '候选处理人姓名',
    `source_type`        varchar(32)  NOT NULL COMMENT '来源类型：user-用户，role-角色，depart_leader-部门负责人，depart_role-部门岗位，starter_supervisor-发起人直属上级，starter_select-审批人自选',
    `source_id`          varchar(64)  DEFAULT NULL COMMENT '来源ID，角色或部门等',
    `status`             varchar(20)  NOT NULL DEFAULT 'active' COMMENT '状态：active-有效，claimed-已认领，canceled-已取消',
    `create_by`          varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`        datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`          varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`        datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`        int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`        datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`          varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wftc_tenant_task_user_active` (`tenant_id`, `task_id`, `candidate_user_id`, `delete_flag`) USING BTREE,
    KEY `idx_wftc_tenant_user_status` (`tenant_id`, `candidate_user_id`, `status`, `delete_flag`) USING BTREE,
    KEY `idx_wftc_tenant_flowable_task` (`tenant_id`, `flowable_task_id`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-任务候选人表';


CREATE TABLE `wf_approval_record`
(
    `id`                      varchar(64)   NOT NULL COMMENT '主键id',
    `tenant_id`               varchar(64)   DEFAULT '0' COMMENT '租户ID',
    `process_instance_id`     varchar(64)   NOT NULL COMMENT '审批实例ID',
    `task_id`                 varchar(64)   DEFAULT NULL COMMENT '任务扩展ID',
    `flowable_task_id`        varchar(128)  DEFAULT NULL COMMENT 'Flowable任务ID',
    `node_id`                 varchar(100)  DEFAULT NULL COMMENT '节点ID',
    `node_name`               varchar(100)  DEFAULT NULL COMMENT '节点名称',
    `action`                  varchar(32)   NOT NULL COMMENT '动作：save_draft-保存草稿，start-发起，approve-通过，reject-不通过，return-退回，transfer-转办，add_sign-加签，withdraw-撤回，cc-抄送，urge-催办，timeout_remind-超时提醒，task_cancel-任务取消，branch_match-分支命中，attachment_upload-上传附件，attachment_delete-删除附件，system_complete-系统完成',
    `operator_user_id`        varchar(64)   NOT NULL COMMENT '操作人用户ID',
    `operator_username`       varchar(64)   DEFAULT NULL COMMENT '操作人账号',
    `operator_realname`       varchar(100)  DEFAULT NULL COMMENT '操作人姓名',
    `target_user_id`          varchar(64)   DEFAULT NULL COMMENT '目标用户ID，转办/加签使用',
    `target_username`         varchar(64)   DEFAULT NULL COMMENT '目标账号',
    `target_realname`         varchar(100)  DEFAULT NULL COMMENT '目标姓名',
    `target_node_id`          varchar(100)  DEFAULT NULL COMMENT '目标节点ID，退回使用',
    `target_node_name`        varchar(100)  DEFAULT NULL COMMENT '目标节点名称，退回使用',
    `comment`                 varchar(1000) DEFAULT NULL COMMENT '审批意见',
    `form_data_snapshot_json` json          DEFAULT NULL COMMENT '操作时表单数据快照JSON',
    `operate_time`            datetime      NOT NULL COMMENT '操作时间',
    `create_by`               varchar(64)   DEFAULT NULL COMMENT '创建人',
    `create_time`             datetime      DEFAULT NULL COMMENT '创建时间',
    `update_by`               varchar(64)   DEFAULT NULL COMMENT '更新人',
    `update_time`             datetime      DEFAULT NULL COMMENT '更新时间',
    `delete_flag`             int           DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`             datetime      DEFAULT NULL COMMENT '删除时间',
    `delete_by`               varchar(64)   DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_wfar_tenant_instance_time` (`tenant_id`, `process_instance_id`, `delete_flag`, `operate_time`) USING BTREE,
    KEY `idx_wfar_tenant_operator_time` (`tenant_id`, `operator_user_id`, `delete_flag`, `operate_time`) USING BTREE,
    KEY `idx_wfar_tenant_task` (`tenant_id`, `task_id`, `delete_flag`) USING BTREE,
    KEY `idx_wfar_tenant_action_time` (`tenant_id`, `action`, `delete_flag`, `operate_time`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-审批记录表';


CREATE TABLE `wf_admin_operation_record`
(
    `id`                   varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`            varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_instance_id`  varchar(64)  NOT NULL COMMENT '审批实例ID',
    `task_id`              varchar(64)  DEFAULT NULL COMMENT '任务扩展ID，终止流程时可为空',
    `operation_type`       varchar(32)  NOT NULL COMMENT '维护动作：reassign-改派，terminate-终止，resend_notice-补发通知',
    `operation_reason`     varchar(500) NOT NULL COMMENT '维护原因',
    `before_snapshot_json` json         DEFAULT NULL COMMENT '动作前关键数据快照JSON',
    `after_snapshot_json`  json         DEFAULT NULL COMMENT '动作后关键数据快照JSON',
    `operator_user_id`     varchar(64)  NOT NULL COMMENT '操作人用户ID',
    `operator_username`    varchar(64)  DEFAULT NULL COMMENT '操作人账号',
    `operator_realname`    varchar(100) DEFAULT NULL COMMENT '操作人姓名',
    `operate_time`         datetime     NOT NULL COMMENT '操作时间',
    `status`               varchar(20)  NOT NULL DEFAULT 'success' COMMENT '结果状态：success-成功，failed-失败',
    `error_message`        varchar(500) DEFAULT NULL COMMENT '失败原因',
    `create_by`            varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`          datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`            varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`          datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`          int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`          datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`            varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_wfaor_tenant_instance_time` (`tenant_id`, `process_instance_id`, `delete_flag`, `operate_time`) USING BTREE,
    KEY `idx_wfaor_tenant_task` (`tenant_id`, `task_id`, `delete_flag`) USING BTREE,
    KEY `idx_wfaor_tenant_type_time` (`tenant_id`, `operation_type`, `delete_flag`, `operate_time`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-流程监控维护记录表';


CREATE TABLE `wf_cc_record`
(
    `id`                  varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`           varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_instance_id` varchar(64)  NOT NULL COMMENT '审批实例ID',
    `process_model_id`    varchar(64)  NOT NULL COMMENT '流程模型版本ID',
    `task_id`             varchar(64)  DEFAULT NULL COMMENT '触发抄送的任务ID',
    `node_id`             varchar(100) DEFAULT NULL COMMENT '触发节点ID',
    `node_name`           varchar(100) DEFAULT NULL COMMENT '触发节点名称',
    `trigger_action`      varchar(32)  NOT NULL COMMENT '触发动作：start-发起，approve-通过，process_finished-流程结束，manual-手动抄送',
    `source_type`         varchar(32)  DEFAULT NULL COMMENT '抄送来源：user-用户，role-角色，depart-部门，starter_supervisor-发起人直属上级，runtime_select-运行时选择',
    `source_id`           varchar(64)  DEFAULT NULL COMMENT '来源ID',
    `receiver_user_id`    varchar(64)  NOT NULL COMMENT '接收人用户ID',
    `receiver_username`   varchar(64)  DEFAULT NULL COMMENT '接收人账号',
    `receiver_realname`   varchar(100) DEFAULT NULL COMMENT '接收人姓名',
    `status`              varchar(20)  NOT NULL DEFAULT 'unread' COMMENT '状态：unread-未读，read-已读，canceled-已取消',
    `read_time`           datetime     DEFAULT NULL COMMENT '阅读时间',
    `message_id`          varchar(64)  DEFAULT NULL COMMENT '关联站内消息ID',
    `remark`              varchar(500) DEFAULT NULL COMMENT '备注',
    `create_by`           varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`         datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`           varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`         datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`         int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`         datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`           varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wfcc_tenant_instance_receiver_active` (`tenant_id`, `process_instance_id`, `receiver_user_id`, `delete_flag`) USING BTREE,
    KEY `idx_wfcc_tenant_receiver_status_time` (`tenant_id`, `receiver_user_id`, `status`, `delete_flag`, `create_time`) USING BTREE,
    KEY `idx_wfcc_tenant_instance` (`tenant_id`, `process_instance_id`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-抄送记录表';


CREATE TABLE `wf_reminder_record`
(
    `id`                  varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`           varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_instance_id` varchar(64)  NOT NULL COMMENT '审批实例ID',
    `task_id`             varchar(64)  NOT NULL COMMENT '任务扩展ID',
    `flowable_task_id`    varchar(128) DEFAULT NULL COMMENT 'Flowable任务ID',
    `remind_type`         varchar(32)  NOT NULL COMMENT '提醒类型：urge-人工催办，timeout-超时提醒',
    `sender_user_id`      varchar(64)  DEFAULT NULL COMMENT '发送人用户ID；系统超时提醒为空或system',
    `sender_username`     varchar(64)  DEFAULT NULL COMMENT '发送人账号',
    `sender_realname`     varchar(100) DEFAULT NULL COMMENT '发送人姓名',
    `receiver_user_id`    varchar(64)  NOT NULL COMMENT '接收人用户ID',
    `receiver_username`   varchar(64)  DEFAULT NULL COMMENT '接收人账号',
    `receiver_realname`   varchar(100) DEFAULT NULL COMMENT '接收人姓名',
    `message_id`          varchar(64)  DEFAULT NULL COMMENT '关联站内消息ID',
    `remind_round`        int          DEFAULT NULL COMMENT '第几轮提醒，催办默认为1',
    `operate_time`        datetime     NOT NULL COMMENT '提醒时间',
    `remark`              varchar(500) DEFAULT NULL COMMENT '备注',
    `create_by`           varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`         datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`           varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`         datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`         int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`         datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`           varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wfrr_timeout_round` (`tenant_id`, `task_id`, `receiver_user_id`, `remind_type`, `remind_round`, `delete_flag`) USING BTREE,
    KEY `idx_wfrr_tenant_task_type_time` (`tenant_id`, `task_id`, `remind_type`, `delete_flag`, `operate_time`) USING BTREE,
    KEY `idx_wfrr_tenant_receiver_time` (`tenant_id`, `receiver_user_id`, `delete_flag`, `operate_time`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-催办与超时提醒记录表';


CREATE TABLE `wf_attachment`
(
    `id`                  varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`           varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_instance_id` varchar(64)  NOT NULL COMMENT '审批实例ID',
    `task_id`             varchar(64)  DEFAULT NULL COMMENT '任务扩展ID',
    `approval_record_id`  varchar(64)  DEFAULT NULL COMMENT '审批记录ID',
    `node_id`             varchar(100) DEFAULT NULL COMMENT '上传节点ID',
    `node_name`           varchar(100) DEFAULT NULL COMMENT '上传节点名称',
    `file_id`             varchar(64)  NOT NULL COMMENT '文件ID，对应sys_files.id',
    `file_relation_id`    varchar(64)  DEFAULT NULL COMMENT '文件业务关联ID，对应sys_file_relation.id',
    `attachment_source`   varchar(32)  NOT NULL COMMENT '来源：start-发起申请上传，task-办理任务上传，comment-审批意见附件',
    `uploader_user_id`    varchar(64)  NOT NULL COMMENT '上传人用户ID',
    `uploader_username`   varchar(64)  DEFAULT NULL COMMENT '上传人账号',
    `uploader_realname`   varchar(100) DEFAULT NULL COMMENT '上传人姓名',
    `status`              varchar(20)  NOT NULL DEFAULT 'active' COMMENT '状态：active-有效，deleted-已删除',
    `sort_order`          int          DEFAULT '0' COMMENT '排序',
    `remark`              varchar(500) DEFAULT NULL COMMENT '备注',
    `create_by`           varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`         datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`           varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`         datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`         int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`         datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`           varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wfatt_tenant_instance_file_active` (`tenant_id`, `process_instance_id`, `file_id`, `delete_flag`) USING BTREE,
    KEY `idx_wfatt_tenant_instance` (`tenant_id`, `process_instance_id`, `status`, `delete_flag`, `sort_order`) USING BTREE,
    KEY `idx_wfatt_tenant_task` (`tenant_id`, `task_id`, `delete_flag`) USING BTREE,
    KEY `idx_wfatt_tenant_record` (`tenant_id`, `approval_record_id`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-审批附件表';


CREATE TABLE `wf_branch_record`
(
    `id`                      varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`               varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_instance_id`     varchar(64)  NOT NULL COMMENT '审批实例ID',
    `process_model_id`        varchar(64)  NOT NULL COMMENT '流程模型版本ID',
    `source_node_id`          varchar(100) NOT NULL COMMENT '分支来源节点ID',
    `source_node_name`        varchar(100) DEFAULT NULL COMMENT '分支来源节点名称',
    `branch_id`               varchar(100) NOT NULL COMMENT '命中分支ID，默认分支可使用default',
    `branch_name`             varchar(100) DEFAULT NULL COMMENT '命中分支名称',
    `target_node_id`          varchar(100) NOT NULL COMMENT '目标节点ID',
    `target_node_name`        varchar(100) DEFAULT NULL COMMENT '目标节点名称',
    `condition_snapshot_json` json         DEFAULT NULL COMMENT '判断条件快照JSON',
    `form_data_snapshot_json` json         DEFAULT NULL COMMENT '判断时表单数据快照JSON',
    `matched_time`            datetime     NOT NULL COMMENT '命中时间',
    `create_by`               varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`             datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`               varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`             datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`             int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`             datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`               varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_wfbr_tenant_instance_time` (`tenant_id`, `process_instance_id`, `delete_flag`, `matched_time`) USING BTREE,
    KEY `idx_wfbr_tenant_source` (`tenant_id`, `process_model_id`, `source_node_id`, `delete_flag`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-条件分支命中记录表';


CREATE TABLE `wf_archive_record`
(
    `id`                       varchar(64)  NOT NULL COMMENT '主键id',
    `tenant_id`                varchar(64)  DEFAULT '0' COMMENT '租户ID',
    `process_instance_id`      varchar(64)  NOT NULL COMMENT '流程实例ID',
    `process_model_id`         varchar(64)  NOT NULL COMMENT '流程模型版本ID',
    `category_id`              varchar(64)  DEFAULT NULL COMMENT '流程分类ID快照，对应wf_process_category.id',
    `category_name`            varchar(100) DEFAULT NULL COMMENT '流程分类名称快照',
    `process_key`              varchar(100) NOT NULL COMMENT '流程定义编码快照',
    `process_name`             varchar(100) NOT NULL COMMENT '流程定义名称快照',
    `process_version`          int          NOT NULL COMMENT '流程定义版本快照',
    `form_instance_id`         varchar(64)  NOT NULL COMMENT '表单实例ID',
    `form_definition_id`       varchar(64)  NOT NULL COMMENT '表单定义版本ID',
    `instance_no`              varchar(64)  NOT NULL COMMENT '审批编号快照',
    `instance_title`           varchar(200) NOT NULL COMMENT '实例标题快照',
    `starter_user_id`          varchar(64)  NOT NULL COMMENT '发起人用户ID快照',
    `starter_username`         varchar(64)  DEFAULT NULL COMMENT '发起人账号快照',
    `starter_realname`         varchar(100) DEFAULT NULL COMMENT '发起人姓名快照',
    `instance_status`          varchar(20)  NOT NULL COMMENT '归档时流程实例状态，对应wf_process_instance.status：approved-已通过，rejected-不通过，terminated-已终止',
    `process_start_time`       datetime     DEFAULT NULL COMMENT '流程发起时间快照',
    `process_end_time`         datetime     DEFAULT NULL COMMENT '流程结束时间快照',
    `archive_source`           varchar(32)  NOT NULL COMMENT '归档来源：auto-正常结束自动归档，monitor_manual-流程监控手动归档，archive_manual-流程归档手动归档',
    `archive_reason`           varchar(500) DEFAULT NULL COMMENT '归档说明',
    `archiver_user_id`         varchar(64)  DEFAULT NULL COMMENT '归档人用户ID，自动归档可为空或system',
    `archiver_username`        varchar(64)  DEFAULT NULL COMMENT '归档人账号',
    `archiver_realname`        varchar(100) DEFAULT NULL COMMENT '归档人姓名',
    `archive_time`             datetime     NOT NULL COMMENT '归档时间',
    `create_by`                varchar(64)  DEFAULT NULL COMMENT '创建人',
    `create_time`              datetime     DEFAULT NULL COMMENT '创建时间',
    `update_by`                varchar(64)  DEFAULT NULL COMMENT '更新人',
    `update_time`              datetime     DEFAULT NULL COMMENT '更新时间',
    `delete_flag`              int          DEFAULT '0' COMMENT '删除标志：0-未删除，1-已删除',
    `delete_time`              datetime     DEFAULT NULL COMMENT '删除时间',
    `delete_by`                varchar(64)  DEFAULT NULL COMMENT '删除人',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE KEY `uk_wfarc_tenant_instance_active` (`tenant_id`, `process_instance_id`, `delete_flag`) USING BTREE,
    KEY `idx_wfarc_tenant_key_time` (`tenant_id`, `process_key`, `delete_flag`, `archive_time`) USING BTREE,
    KEY `idx_wfarc_tenant_category_time` (`tenant_id`, `category_id`, `delete_flag`, `archive_time`) USING BTREE,
    KEY `idx_wfarc_tenant_model_time` (`tenant_id`, `process_model_id`, `delete_flag`, `archive_time`) USING BTREE,
    KEY `idx_wfarc_tenant_starter_time` (`tenant_id`, `starter_user_id`, `delete_flag`, `archive_time`) USING BTREE,
    KEY `idx_wfarc_tenant_status_time` (`tenant_id`, `instance_status`, `delete_flag`, `archive_time`) USING BTREE
) ENGINE = InnoDB COMMENT ='审批中心-流程归档记录表';
