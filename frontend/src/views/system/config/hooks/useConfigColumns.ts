import type { Ref } from 'vue';
import type { SysConfigInfo } from '#/api/system/config';
import type { TablePaginationConfig } from '#/composables/Table';

import { h } from 'vue';

import { useAccess } from '@vben/access';

import { Space } from 'ant-design-vue';

import { defineTableColumns } from '#/composables/Table';
import { permissionCodes } from '#/constants/permissions';

export function getConfigColumns(
  filterState: Ref<Record<string, unknown>>,
  emit: (event: 'delete' | 'edit', record: SysConfigInfo) => void,
  pagination: TablePaginationConfig,
) {
  const { hasAccessByCodes } = useAccess();
  const columns = [
    { dataIndex: 'configCode', title: '配置项编码', options: { width: 200 } },
    { dataIndex: 'configName', title: '配置项名称', options: { width: 200 } },
    { dataIndex: 'configValue', title: '配置项值', options: { width: 360 } },
    ...(hasAccessByCodes([permissionCodes.config.edit]) ? [{
      dataIndex: 'action',
      title: '操作',
      options: {
        width: 160,
        fixed: 'right' as const,
        hasFilter: false,
        customRender: ({ record }: { record: SysConfigInfo }) => h(Space, { size: 'middle' }, () => [
          h('a', { onClick: () => emit('edit', record) }, '编辑'),
          h('a', { class: 'text-red-500', onClick: () => emit('delete', record) }, '删除'),
        ]),
      },
    }] : []),
  ];

  return defineTableColumns<SysConfigInfo>(columns, filterState, emit, pagination, {
    minTableWidth: 920,
    tableKey: 'system_config',
  });
}
