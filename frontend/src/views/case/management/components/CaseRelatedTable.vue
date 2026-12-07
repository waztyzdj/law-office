<script setup lang="ts" generic="T extends { key: string }">
import type { TableColumnsType, TablePaginationConfig } from 'ant-design-vue';

import { ref, watch } from 'vue';
import { Alert, Button, Spin } from 'ant-design-vue';

import { BaseTable } from '#/components/BaseTable';

const props = withDefaults(defineProps<{
  id: string;
  title: string;
  rows: T[];
  columns?: TableColumnsType<T>;
  loading?: boolean;
  error?: string;
  minWidth?: number;
}>(), {
  columns: () => [],
  loading: false,
  error: '',
  minWidth: 640,
});

const emit = defineEmits<{ retry: [] }>();
const currentPage = ref(1);
watch(() => props.rows, () => { currentPage.value = 1; });
function handlePageChange(pagination: TablePaginationConfig) {
  currentPage.value = pagination.current ?? 1;
}
</script>

<template>
  <section :id="id" class="related-section" :aria-labelledby="`${id}-title`">
    <div class="related-heading">
      <h2 :id="`${id}-title`">{{ title }}</h2>
      <span v-if="!loading && !error && !rows.length" class="related-empty">（暂无数据）</span>
      <div v-if="$slots.actions" class="related-actions"><slot name="actions" /></div>
    </div>
    <Alert v-if="error" type="error" :message="error" show-icon class="related-error">
      <template #action><Button type="primary" ghost @click="emit('retry')">重试</Button></template>
    </Alert>
    <Spin v-else-if="loading && !rows.length" class="related-loading" />
    <BaseTable
      v-else-if="rows.length"
      :columns="columns"
      :data-source="rows"
      :loading="loading"
      :pagination="rows.length > 10 ? { current: currentPage, total: rows.length, pageSize: 10, showSizeChanger: false } : false"
      :scroll="{ x: minWidth }"
      :show-card="false"
      :show-toolbar="false"
      :bordered="false"
      row-key="key"
      size="small"
      class="related-table"
      @change="handlePageChange"
    >
      <template #emptyText>暂无数据</template>
    </BaseTable>
  </section>
</template>

<style scoped>
.related-section {
  min-width: 0;
  padding: 16px 20px;
  border: 1px solid hsl(var(--border));
  border-radius: 8px;
  background: hsl(var(--background));
  scroll-margin-top: 16px;
}
.related-heading {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 4px;
}
.related-heading h2 {
  margin: 0;
  color: hsl(var(--primary));
  font-size: 15px;
  font-weight: 600;
}
.related-empty {
  color: hsl(var(--muted-foreground));
  font-size: 13px;
}
.related-actions {
  margin-left: auto;
}
.related-error,
.related-table {
  margin-top: 14px;
}
.related-loading {
  display: block;
  margin-top: 16px;
  text-align: center;
}
.related-table :deep(.ant-table-thead > tr > th) {
  text-align: center !important;
}
.related-table :deep(.ant-table-cell) {
  overflow-wrap: anywhere;
}
@media (max-width: 640px) {
  .related-section { padding: 12px; }
}
</style>
