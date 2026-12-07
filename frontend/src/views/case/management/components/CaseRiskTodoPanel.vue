<script setup lang="ts">
import type { CaseRiskTodo, CaseTodoOpenPayload } from '#/api/case/todo';

import { computed, onActivated, onMounted } from 'vue';
import { useAccess } from '@vben/access';
import { Alert, Button } from 'ant-design-vue';

import { getCaseRiskTodoOpenPayload } from '#/api/case/todo';
import { permissionCodes } from '#/constants/permissions';

import CaseRiskTodoTable from './CaseRiskTodoTable.vue';
import { useCaseRiskTodoTable } from '../hooks/useCaseRiskTodoTable';

const props = withDefaults(defineProps<{ done?: boolean }>(), { done: false });
const emit = defineEmits<{ open: [payload: CaseTodoOpenPayload] }>();
const { hasAccessByCodes } = useAccess();
const canView = computed(() =>
  hasAccessByCodes([permissionCodes.case.view, permissionCodes.case.edit]),
);
const {
  activeFilters,
  dataSource,
  failed,
  handleTableChange,
  loadData,
  loading,
  pagination,
} = useCaseRiskTodoTable(props.done);
let loaded = false;

async function load() {
  if (!canView.value) return;
  await loadData();
  if (!failed.value) loaded = true;
}

function handleOpen(record: CaseRiskTodo) {
  emit('open', getCaseRiskTodoOpenPayload(record));
}

onMounted(load);
onActivated(() => {
  if (loaded) void load();
});

defineExpose({ load });
</script>

<template>
  <section v-if="canView" class="case-risk-todos">
    <Alert v-if="failed" type="error" message="案件任务加载失败" show-icon>
      <template #action>
        <Button size="small" @click="load">重试</Button>
      </template>
    </Alert>
    <CaseRiskTodoTable
      v-else
      :active-filters="activeFilters"
      :data-source="dataSource"
      :done="done"
      :loading="loading"
      :pagination="pagination"
      @change="handleTableChange"
      @open="handleOpen"
    />
  </section>
</template>

<style scoped>
.case-risk-todos { min-width: 0; margin-bottom: 20px; padding: 16px; background: hsl(var(--background)); border-radius: 8px; }
</style>
