<script setup lang="ts">
import type { TableProps } from 'ant-design-vue';
import type { SysConfigInfo } from '#/api/system/config';
import type { TablePaginationConfig } from '#/composables/Table';

import { computed, toRef } from 'vue';

import { BaseTable } from '#/components/BaseTable';
import { permissionCodes } from '#/constants/permissions';

import { getConfigColumns } from '../hooks/useConfigColumns';

const props = defineProps<{
  activeFilters: Record<string, unknown>;
  dataSource: SysConfigInfo[];
  loading: boolean;
  pagination: TablePaginationConfig;
}>();
const emit = defineEmits<{
  add: [];
  change: Parameters<NonNullable<TableProps['onChange']>>;
  delete: [record: SysConfigInfo];
  edit: [record: SysConfigInfo];
}>();
const filters = toRef(props, 'activeFilters');
const emitColumnAction = (event: 'delete' | 'edit', record: SysConfigInfo) => {
  if (event === 'delete') emit('delete', record);
  else emit('edit', record);
};
const tableConfig = computed(() => getConfigColumns(filters, emitColumnAction, props.pagination));
const toolbarButtons = [{
  key: 'add', label: '新增配置项', permissionCode: permissionCodes.config.edit,
  type: 'primary' as const, onClick: () => emit('add'),
}];
</script>

<template>
  <BaseTable
    :columns="tableConfig.columns"
    :data-source="dataSource"
    :loading="loading"
    :pagination="pagination"
    :scroll="tableConfig.scroll"
    :toolbar-buttons="toolbarButtons"
    row-key="id"
    @change="(pag, filters, sorter, extra) => emit('change', pag, filters, sorter, extra)"
  />
</template>
