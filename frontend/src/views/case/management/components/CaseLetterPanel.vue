<script setup lang="ts">
import type { CaseLetter } from '#/api/case/application';
import type { TableColumnsType } from 'ant-design-vue';

import { h, ref, watch } from 'vue';
import { Button, Tag } from 'ant-design-vue';
import { applicationStatusLabels, listCaseLetters } from '#/api/case/application';
import CaseRelatedTable from './CaseRelatedTable.vue';

const props = defineProps<{ caseId: string; disabled: boolean; readOnly?: boolean }>();
const emit = defineEmits<{ view: [id: string]; count: [value: number] }>();
const rows = ref<Array<CaseLetter & { key: string }>>([]);
const loading = ref(false);
const failed = ref(false);
let invocation = 0;
const columns: TableColumnsType = [
  { title: '函件名称', dataIndex: 'letterTitle', width: 230, ellipsis: true },
  { title: '类型', dataIndex: 'letterType', width: 210, align: 'center', ellipsis: true },
  { title: '收函单位', dataIndex: 'recipientName', width: 180, ellipsis: true,
    customRender: ({ record }) => record.content?.recipientOrganization || record.recipientName },
  { title: '份数', dataIndex: 'copies', width: 80, align: 'right' },
  { title: '取件方式', dataIndex: 'deliveryMethod', width: 100, align: 'center',
    customRender: ({ text }) => text === 'express' ? '快递' : text === 'pickup' ? '自取' : '' },
  { title: '申请人', dataIndex: 'applicantName', width: 130 },
  { title: '申请时间', dataIndex: 'appliedAt', width: 180, align: 'center', customRender: ({ text }) => text?.replace('T', ' ') },
  { title: '状态', dataIndex: 'letterStatus', width: 110, align: 'center', customRender: ({ record }) => h(Tag,
    { color: record.letterStatus === 'rejected' ? 'error' : record.letterStatus === 'pending' ? 'processing' : 'success' },
    () => applicationStatusLabels[record.letterStatus] || record.letterStatus) },
  { title: '操作', key: 'action', width: 130, fixed: 'right', align: 'center', customRender: ({ record }) => h(Button,
    { type: 'link', disabled: props.disabled || loading.value, onClick: () => emit('view', record.id) }, () => record.canReview && !props.readOnly ? '审核' : '查看详情') },
];
async function load() {
  const current = ++invocation;
  loading.value = true;
  failed.value = false;
  try {
    const result = await listCaseLetters(props.caseId);
    if (current === invocation) {
      rows.value = result.map((row) => ({ ...row, key: row.id }));
      emit('count', rows.value.length);
    }
  } catch {
    if (current === invocation) failed.value = true;
  } finally {
    if (current === invocation) loading.value = false;
  }
}
watch(() => props.caseId, () => { rows.value = []; emit('count', 0); void load(); }, { immediate: true });
defineExpose({ load });
</script>

<template>
  <CaseRelatedTable id="case-letters" title="函件" :rows="rows" :columns="columns" :loading="loading"
    :error="failed ? '函件申请加载失败，请重试' : ''" :min-width="1350" @retry="load">
  </CaseRelatedTable>
</template>
