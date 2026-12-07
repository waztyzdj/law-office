<script setup lang="ts">
import type { CaseWorkRecord, CaseWorkRecordMaterial } from '#/api/case/work-record';
import type { TableColumnsType } from 'ant-design-vue';

import { computed, h, onBeforeUnmount, ref, watch } from 'vue';
import { PlusOutlined } from '@ant-design/icons-vue';
import { downloadFileFromBlob } from '@vben/utils';
import { Button, Popconfirm, message } from 'ant-design-vue';

import { downloadCaseFile } from '#/api/case/management';
import { deleteCaseWorkRecord, listCaseWorkRecords } from '#/api/case/work-record';

import CaseRelatedTable from './CaseRelatedTable.vue';
import CaseWorkRecordModal from './CaseWorkRecordModal.vue';

interface WorkRecordRow extends CaseWorkRecord {
  key: string;
}

const props = defineProps<{ caseId: string; caseTitle?: string; disabled?: boolean; readOnly?: boolean }>();
const emit = defineEmits<{ changed: []; busy: [value: boolean]; opened: [value: boolean]; count: [value: number] }>();
const rows = ref<WorkRecordRow[]>([]);
const canAdd = ref(false);
const loading = ref(false);
const failed = ref(false);
const removingId = ref<string>();
const modalOpened = ref(false);
const downloadingIds = ref<string[]>([]);
const modal = ref<InstanceType<typeof CaseWorkRecordModal>>();
const locked = computed(() => !!props.disabled || loading.value || failed.value || !!removingId.value || modalOpened.value);
let invocation = 0;
let mutationVersion = 0;
let active = true;

const columns: TableColumnsType<WorkRecordRow> = [
  { key: 'workDate', title: '工作时间', dataIndex: 'workDate', width: 130, align: 'center' },
  { key: 'content', title: '工作内容', dataIndex: 'content', width: 360, ellipsis: true },
  {
    key: 'materials', title: '材料', width: 280,
    customRender: ({ record }) => h('div', { class: 'work-record-materials' }, record.materials.map((file) =>
      h(Button, {
        key: file.relationId, type: 'link', size: 'small', class: 'work-record-material',
        title: [file.fileNo, file.fileName].filter(Boolean).join(' '),
        loading: downloadingIds.value.includes(file.fileId),
        onClick: () => handleDownload(file),
      }, () => [file.fileNo, file.fileName].filter(Boolean).join(' ')))),
  },
  { key: 'creatorName', title: '添加人员', dataIndex: 'creatorName', width: 130, ellipsis: true },
  {
    key: 'action', title: '操作', width: 190, align: 'center', fixed: 'right',
    customRender: ({ record }) => h('div', { class: 'work-record-actions' }, [
      h(Button, { type: 'link', size: 'small', disabled: locked.value, onClick: () => handleOpen(record, true) }, () => '查看'),
      ...(record.canEdit && !props.readOnly ? [h(Button, {
        type: 'link', size: 'small', disabled: locked.value, onClick: () => handleOpen(record),
      }, () => '编辑')] : []),
      ...(record.canDelete && !props.readOnly ? [h(Popconfirm, {
        title: '删除这条办案记录及其材料关联？', okText: '删除', cancelText: '取消', disabled: locked.value,
        onConfirm: () => handleDelete(record),
      }, { default: () => h(Button, {
        type: 'link', size: 'small', danger: true, disabled: locked.value, loading: removingId.value === record.id,
      }, () => '删除') })] : []),
    ]),
  },
];

async function refresh() {
  const current = ++invocation;
  if (!props.caseId) {
    rows.value = [];
    emit('count', 0);
    canAdd.value = false;
    failed.value = false;
    loading.value = false;
    return;
  }
  loading.value = true;
  failed.value = false;
  try {
    const result = await listCaseWorkRecords(props.caseId);
    if (current !== invocation) return;
    rows.value = result.records.map((row) => ({ ...row, key: row.id }));
    emit('count', rows.value.length);
    canAdd.value = result.canAdd;
  } catch {
    if (current === invocation) {
      failed.value = true;
      canAdd.value = false;
    }
  } finally {
    if (current === invocation) loading.value = false;
  }
}

function handleOpen(record?: CaseWorkRecord, readonly = false) {
  if (locked.value || (props.readOnly && !readonly) || (!record && (!canAdd.value || props.readOnly))) return;
  modal.value?.open(record, readonly);
}

function handleOpened(value: boolean) {
  if (!active) return;
  modalOpened.value = value;
  emit('opened', value);
}

function handleModalBusy(value: boolean) {
  if (active) emit('busy', value);
}

async function handleSaved() {
  const current = mutationVersion;
  await refresh();
  if (active && current === mutationVersion) emit('changed');
}

async function handleDelete(record: CaseWorkRecord) {
  if (locked.value || props.readOnly || !record.canDelete) return;
  const current = mutationVersion;
  removingId.value = record.id;
  emit('busy', true);
  try {
    await deleteCaseWorkRecord(record.id, record.revision);
    if (!active || current !== mutationVersion) return;
    message.success('办案记录已删除');
    await refresh();
    if (active && current === mutationVersion) emit('changed');
  } finally {
    if (active && current === mutationVersion) {
      removingId.value = undefined;
      emit('busy', false);
    }
  }
}

async function handleDownload(file: CaseWorkRecordMaterial) {
  if (downloadingIds.value.includes(file.fileId)) return;
  downloadingIds.value = [...downloadingIds.value, file.fileId];
  try {
    await downloadFileFromBlob({ source: await downloadCaseFile(file.fileId), fileName: file.fileName });
  } finally {
    downloadingIds.value = downloadingIds.value.filter((id) => id !== file.fileId);
  }
}

watch(() => props.caseId, () => {
  mutationVersion++;
  removingId.value = undefined;
  modalOpened.value = false;
  rows.value = [];
  emit('count', 0);
  canAdd.value = false;
  emit('busy', false);
  emit('opened', false);
  void refresh();
}, { immediate: true });
onBeforeUnmount(() => {
  active = false;
  invocation++;
  mutationVersion++;
  emit('busy', false);
  emit('opened', false);
});
defineExpose({ refresh });
</script>

<template>
  <CaseRelatedTable
    id="case-work-records" title="办案记录" :rows="rows" :columns="columns" :loading="loading"
    :error="failed ? '办案记录加载失败，请重试' : ''" :min-width="1090" @retry="refresh"
  >
    <template #actions>
      <Button v-if="canAdd && !readOnly" type="primary" ghost :disabled="locked" @click="handleOpen()"><PlusOutlined />添加办案记录</Button>
    </template>
  </CaseRelatedTable>
  <CaseWorkRecordModal ref="modal" :case-id="caseId" :case-title="caseTitle" :can-add="canAdd && !readOnly" :disabled="disabled"
    @saved="handleSaved" @busy="handleModalBusy" @opened="handleOpened" />
</template>

<style scoped>
:deep(.work-record-actions) { display: flex; justify-content: center; flex-wrap: wrap; }
:deep(.work-record-materials) { display: grid; min-width: 0; gap: 4px; }
:deep(.work-record-material) { height: auto; padding: 0; text-align: left; white-space: normal; overflow-wrap: anywhere; }
</style>
