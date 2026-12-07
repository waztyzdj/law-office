<script setup lang="ts">
import type { CaseRiskTodo } from '#/api/case/todo';
import type {
  FilterCondition,
  TablePaginationConfig,
} from '#/composables/Table';

import { computed, toRef } from 'vue';

import { BaseTable } from '#/components/BaseTable';

import { getCaseRiskTodoColumns } from '../hooks/useCaseRiskTodoColumns';

interface Props {
  activeFilters: Record<string, FilterCondition | unknown>;
  dataSource: CaseRiskTodo[];
  done: boolean;
  loading: boolean;
  pagination: TablePaginationConfig;
}

const props = defineProps<Props>();
const emit = defineEmits<{
  change: [pagination: unknown, filters: unknown, sorter: unknown];
  open: [record: CaseRiskTodo];
}>();

const filterState = toRef(props, 'activeFilters');
const tableConfig = computed(() =>
  getCaseRiskTodoColumns(
    filterState,
    (event, record) => emit(event, record),
    props.pagination,
    props.done,
  ),
);
</script>

<template>
  <BaseTable
    :columns="tableConfig.columns"
    :data-source="dataSource"
    :loading="loading"
    :pagination="pagination"
    :scroll="tableConfig.scroll"
    :show-card="false"
    row-key="id"
    size="middle"
    @change="(page, filters, sorter) => emit('change', page, filters, sorter)"
  />
</template>
