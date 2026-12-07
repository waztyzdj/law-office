<script setup lang="ts">
import type { CaseContractApplicationDetail } from '#/api/case/application';
import type { TableColumnsType } from 'ant-design-vue';

import { computed, ref } from 'vue';
import { useVbenDrawer } from '@vben/common-ui';
import { Alert, Button, Table, Tag } from 'ant-design-vue';
import { applicationStatusLabels, listCaseContractApplications } from '#/api/case/application';

const props = defineProps<{ readOnly?: boolean }>();
const emit = defineEmits<{ view: [id: string] }>();
const caseId = ref('');
const contractId = ref<string>();
const rows = ref<CaseContractApplicationDetail[]>([]);
const loading = ref(false);
const failed = ref(false);
let invocation = 0;
const filteredRows = computed(() => rows.value.filter((row) => !contractId.value || row.contractId === contractId.value));
const columns: TableColumnsType<CaseContractApplicationDetail> = [
  { title: '合同名称', dataIndex: 'fileName', width: 230, ellipsis: true },
  { title: '份数', dataIndex: 'copies', width: 70, align: 'right' },
  { title: '申请人', dataIndex: 'applicantName', width: 120 },
  { title: '申请时间', dataIndex: 'appliedAt', width: 180, align: 'center' },
  { title: '状态', dataIndex: 'applicationStatus', width: 100, align: 'center' },
  { title: '操作', key: 'action', width: 120, fixed: 'right', align: 'center' },
];
const [Drawer, drawer] = useVbenDrawer({
  title: '合同申请记录', zIndex: 1100, class: 'w-full md:w-[50vw]! md:max-w-none!',
  closeOnClickModal: true, showConfirmButton: false,
  onOpenChange: (open) => { if (!open) invocation++; },
});
async function load() {
  if (!caseId.value) return;
  const current = ++invocation;
  loading.value = true;
  failed.value = false;
  try { const result = await listCaseContractApplications(caseId.value); if (current === invocation) rows.value = result; }
  catch { if (current === invocation) failed.value = true; }
  finally { if (current === invocation) loading.value = false; }
}
function open(id: string, targetContractId?: string) {
  caseId.value = id;
  contractId.value = targetContractId;
  rows.value = [];
  drawer.open();
  void load();
}
defineExpose({ open, load });
</script>

<template>
  <Drawer>
    <Alert v-if="failed" type="error" message="合同申请记录加载失败" show-icon>
      <template #action><Button type="link" @click="load">重试</Button></template>
    </Alert>
    <Table v-else :data-source="filteredRows" :columns="columns" :pagination="false" :loading="loading" :scroll="{ x: 820 }" row-key="id" size="small" class="application-table">
      <template #bodyCell="{ column, record, text }">
        <Tag v-if="column.dataIndex === 'applicationStatus'" :color="record.applicationStatus === 'pending' ? 'processing' : record.applicationStatus === 'rejected' ? 'error' : 'success'">{{ applicationStatusLabels[text] || text }}</Tag>
        <template v-else-if="column.dataIndex === 'appliedAt'">{{ text?.replace('T', ' ') }}</template>
        <Button v-else-if="column.key === 'action'" type="link" @click="emit('view', record.id)">{{ !readOnly && record.canReview ? '审核' : '查看详情' }}</Button>
      </template>
    </Table>
  </Drawer>
</template>

<style scoped>
.application-table :deep(.ant-table-thead > tr > th) { text-align: center; }
</style>
