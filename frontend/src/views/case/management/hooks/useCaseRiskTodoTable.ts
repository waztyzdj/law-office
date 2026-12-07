import type { Ref } from 'vue';
import type { CaseRiskTodo } from '#/api/case/todo';
import type { FilterCondition } from '#/composables/Table';

import { ref } from 'vue';

import { pageCaseRiskTodos } from '#/api/case/todo';
import { useTable } from '#/composables/Table';

export function useCaseRiskTodoTable(done: boolean) {
  const failed = ref(false);
  const filtersKey = done
    ? 'case_done_todo_list_filters'
    : 'case_pending_todo_list_filters';
  const table = useTable({
    apiConfig: {
      fetchData: async (params) => {
        try {
          const result = await pageCaseRiskTodos({ ...params, done });
          failed.value = false;
          return result;
        } catch (error) {
          failed.value = true;
          throw error;
        }
      },
    },
    storageConfig: {
      filtersKey,
    },
  });
  const availableStatuses = new Set(
    done ? ['approved', 'rejected', 'agreed', 'issued'] : ['pending'],
  );
  const savedStatus = table.activeFilters.value.status;
  if (savedStatus && typeof savedStatus === 'object' && 'value' in savedStatus) {
    const savedValue = (savedStatus as { value?: unknown }).value;
    const savedValues = Array.isArray(savedValue) ? savedValue : [savedValue];
    const validValues = savedValues.filter(
      (value): value is string =>
        typeof value === 'string' && availableStatuses.has(value),
    );
    if (validValues.length !== savedValues.length) {
      if (validValues.length > 0) {
        table.activeFilters.value.status = {
          ...(savedStatus as Record<string, unknown>),
          value: Array.isArray(savedValue) ? validValues : validValues[0],
        };
      } else {
        delete table.activeFilters.value.status;
      }
      try {
        localStorage.setItem(filtersKey, JSON.stringify(table.activeFilters.value));
      } catch {
        // localStorage is optional. The in-memory filter state is already normalized.
      }
    }
  }

  return {
    activeFilters: table.activeFilters as Ref<
      Record<string, FilterCondition | unknown>
    >,
    dataSource: table.dataSource as Ref<CaseRiskTodo[]>,
    failed,
    handleTableChange: table.handleTableChange,
    loadData: table.loadData,
    loading: table.loading,
    pagination: table.pagination,
  };
}
