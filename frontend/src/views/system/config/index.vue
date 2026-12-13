<script setup lang="ts">
import type { SysConfigInfo } from '#/api/system/config';

import { onMounted, ref } from 'vue';

import ConfigFormDrawer from './components/ConfigFormDrawer.vue';
import ConfigTable from './components/ConfigTable.vue';
import { useConfigTable } from './hooks/useConfigTable';

const {
  activeFilters, dataSource, handleDelete, handleTableChange, loadData, loading, pagination,
} = useConfigTable();
const formDrawer = ref<InstanceType<typeof ConfigFormDrawer>>();

function handleAdd() {
  formDrawer.value?.open({ mode: 'create' });
}

function handleEdit(record: SysConfigInfo) {
  formDrawer.value?.open({ mode: 'edit', record });
}

onMounted(loadData);
</script>

<template>
  <div class="p-4">
    <ConfigTable
      :active-filters="activeFilters"
      :data-source="dataSource"
      :loading="loading"
      :pagination="pagination"
      @add="handleAdd"
      @change="handleTableChange"
      @delete="handleDelete"
      @edit="handleEdit"
    />
    <ConfigFormDrawer ref="formDrawer" @success="loadData" />
  </div>
</template>
