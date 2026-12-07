<script setup lang="ts">
import type { CaseContractFile } from '#/api/case/contract';
import type { CaseClosureMaterialPurpose, CaseFile } from '#/api/case/management';
import type { TableColumnsType } from 'ant-design-vue';

import { computed, h, ref, watch } from 'vue';
import { UploadOutlined } from '@ant-design/icons-vue';
import { downloadFileFromBlob } from '@vben/utils';
import { Alert, Button, Input, Modal, Popconfirm, Spin, Upload, message } from 'ant-design-vue';

import { downloadCaseFile, removeCaseFile, saveCaseClosureInsight, uploadCaseFile } from '#/api/case/management';
import { closureMaterialSections } from '../constants';
import CaseRelatedTable from './CaseRelatedTable.vue';

interface MaterialRow extends CaseFile {
  key: string;
}

const props = defineProps<{
  caseId: string;
  revision: number;
  files: CaseFile[];
  formalContracts: CaseContractFile[];
  lawyerInsight?: string;
  canEdit: boolean;
  loading: boolean;
  disabled: boolean;
  failed: boolean;
  contractsFailed: boolean;
  lifecycleFailed: boolean;
}>();
const emit = defineEmits<{ changed: []; retry: []; busy: [busy: boolean] }>();
const uploading = ref<CaseClosureMaterialPurpose>();
const removing = ref<string>();
const downloadingIds = ref<string[]>([]);
const editingInsight = ref(false);
const insightDraft = ref('');
const savingInsight = ref(false);
const locked = computed(() => props.disabled || props.loading || !!uploading.value || !!removing.value || savingInsight.value);
const attachmentsLocked = computed(() => locked.value || props.failed || props.lifecycleFailed);
const sections = computed(() => closureMaterialSections.map((section) => ({
  ...section,
  rows: props.files.filter((file) => file.bizPurpose === section.purpose)
    .map((file) => ({ ...file, key: file.relationId })),
})));
const contractRows = computed(() => props.formalContracts
  .filter((file) => ['approved', 'effective', 'terminated'].includes(file.contractStatus))
  .map((file) => ({ ...file, key: file.id })));
const contractColumns: TableColumnsType<CaseContractFile & { key: string }> = [
  { key: 'fileNo', dataIndex: 'fileNo', title: '编号', align: 'left', width: 190, ellipsis: true },
  { key: 'fileName', dataIndex: 'fileName', title: '文件名称', align: 'left', width: 340, ellipsis: true },
  { key: 'applicantName', dataIndex: 'applicantName', title: '上传人', align: 'left', width: 130, ellipsis: true },
  { key: 'appliedAt', dataIndex: 'appliedAt', title: '上传时间', align: 'center', width: 180,
    customRender: ({ text }) => typeof text === 'string' ? text.replace('T', ' ') : '' },
  { key: 'remark', title: '备注', align: 'left', width: 230, customRender: () => '系统文件（不可删除）' },
];
const materialColumns: TableColumnsType<MaterialRow> = [
  { key: 'fileNo', dataIndex: 'fileNo', title: '编号', align: 'left', width: 190, ellipsis: true },
  { key: 'fileName', dataIndex: 'fileName', title: '文件名称', align: 'left', width: 340, ellipsis: true },
  { key: 'createBy', dataIndex: 'createBy', title: '上传人', align: 'left', width: 130, ellipsis: true },
  { key: 'createTime', dataIndex: 'createTime', title: '上传时间', align: 'center', width: 180,
    customRender: ({ text }) => typeof text === 'string' ? text.replace('T', ' ') : '' },
  {
    key: 'action', title: '操作', align: 'center', width: 150, fixed: 'right',
    customRender: ({ record }) => h('div', { class: 'closure-row-actions' }, [
      h(Button, {
        type: 'link', size: 'small', disabled: locked.value,
        loading: downloadingIds.value.includes(record.fileId), onClick: () => handleDownload(record),
      }, () => '下载'),
      ...(props.canEdit ? [h(Popconfirm, {
        title: '移除该结案附件？', okText: '移除', cancelText: '取消', disabled: attachmentsLocked.value,
        onConfirm: () => handleRemove(record),
      }, { default: () => h(Button, {
        type: 'link', size: 'small', danger: true, disabled: attachmentsLocked.value,
        loading: removing.value === record.relationId,
      }, () => '移除') })] : []),
    ]),
  },
];
// 与现有文件服务白名单一致，服务端仍会校验扩展名和文件内容。
const uploadExtensions = [
  'avi', 'bmp', 'csv', 'doc', 'docx', 'dps', 'et', 'flv', 'gif', 'jpeg', 'jpg',
  'md', 'mkv', 'mov', 'mp4', 'odp', 'ods', 'odt', 'pdf', 'png', 'ppt', 'pptx',
  'rtf', 'txt', 'webp', 'wmv', 'wps', 'xls', 'xlsx',
];
const uploadAccept = uploadExtensions.map((extension) => `.${extension}`).join(',');

watch(() => props.caseId, () => { editingInsight.value = false; insightDraft.value = ''; });

async function handleUpload(file: File, purpose: CaseClosureMaterialPurpose) {
  if (!props.canEdit || attachmentsLocked.value) return false;
  const extension = file.name.split('.').pop()?.toLowerCase();
  if (!extension || !uploadExtensions.includes(extension)) {
    message.warning('该文件格式不支持上传，请选择文档、图片等支持的格式');
    return false;
  }
  if (file.size === 0 || file.size > 20 * 1024 * 1024) {
    message.warning(file.size === 0 ? '不能上传空文件' : '附件上限为 20 MB');
    return false;
  }
  uploading.value = purpose;
  emit('busy', true);
  try {
    await uploadCaseFile(props.caseId, file, purpose);
    message.success('结案附件已上传');
    emit('changed');
  } finally {
    uploading.value = undefined;
    emit('busy', false);
  }
  return false;
}

async function handleDownload(file: CaseFile) {
  if (locked.value || downloadingIds.value.includes(file.fileId)) return;
  downloadingIds.value = [...downloadingIds.value, file.fileId];
  try {
    await downloadFileFromBlob({ source: await downloadCaseFile(file.fileId), fileName: file.fileName });
  } finally {
    downloadingIds.value = downloadingIds.value.filter((id) => id !== file.fileId);
  }
}

async function handleRemove(file: CaseFile) {
  if (!props.canEdit || attachmentsLocked.value) return;
  removing.value = file.relationId;
  emit('busy', true);
  try {
    await removeCaseFile(file.relationId);
    message.success('结案附件已移除');
    emit('changed');
  } finally {
    removing.value = undefined;
    emit('busy', false);
  }
}

function handleEditInsight() {
  if (!props.canEdit || locked.value || props.lifecycleFailed) return;
  insightDraft.value = props.lawyerInsight ?? '';
  editingInsight.value = true;
}

async function handleSaveInsight() {
  if (!props.canEdit || locked.value || props.lifecycleFailed) return;
  const insight = insightDraft.value.trim();
  if (insight.length > 2000) {
    message.warning('律师心得最多填写 2000 个字符');
    return;
  }
  savingInsight.value = true;
  emit('busy', true);
  try {
    await saveCaseClosureInsight({ caseId: props.caseId, revision: props.revision, insight });
    editingInsight.value = false;
    message.success('律师心得已保存');
    emit('changed');
  } finally {
    savingInsight.value = false;
    emit('busy', false);
  }
}
</script>

<template>
  <div class="closure-panel">
    <p class="closure-hint">结案附件和律师心得均为选填，可按需补充。</p>
    <CaseRelatedTable
      id="closure-contracts" title="委托辩护或代理合同、委托书等"
      :rows="contractRows" :columns="contractColumns" :loading="loading"
      :error="contractsFailed ? '正式合同加载失败，请重试' : ''" :min-width="1140" @retry="emit('retry')"
    />
    <CaseRelatedTable
      v-for="section in sections" :id="section.id" :key="section.purpose" :title="section.title"
      :rows="section.rows" :columns="materialColumns" :loading="loading || uploading === section.purpose"
      :error="failed ? '结案附件加载失败，请重试' : ''" :min-width="1060" @retry="emit('retry')"
    >
      <template #actions>
        <Upload
          v-if="canEdit" :accept="uploadAccept" :show-upload-list="false" :disabled="attachmentsLocked"
          :before-upload="(file) => handleUpload(file, section.purpose)"
        >
          <Button type="primary" ghost :disabled="attachmentsLocked" :loading="uploading === section.purpose">
            <template #icon><UploadOutlined /></template>
            上传
          </Button>
        </Upload>
      </template>
    </CaseRelatedTable>
    <section id="closure-lawyer-insight" class="closure-insight" aria-labelledby="closure-lawyer-insight-title">
      <div class="closure-insight-heading">
        <h2 id="closure-lawyer-insight-title">律师心得</h2>
        <Button v-if="canEdit" type="primary" ghost :disabled="locked || lifecycleFailed" @click="handleEditInsight">编辑</Button>
      </div>
      <Alert v-if="lifecycleFailed" type="error" message="律师心得加载失败，请重试" show-icon>
        <template #action><Button type="primary" ghost @click="emit('retry')">重试</Button></template>
      </Alert>
      <Spin v-else :spinning="loading">
        <div v-if="lawyerInsight" class="closure-insight-content">{{ lawyerInsight }}</div>
      </Spin>
    </section>
    <Modal
      v-model:open="editingInsight" title="律师心得" :z-index="1100" :width="600"
      :confirm-loading="savingInsight" :closable="!savingInsight" :mask-closable="!savingInsight"
      :keyboard="!savingInsight" :cancel-button-props="{ disabled: savingInsight }"
      :ok-button-props="{ disabled: !canEdit || loading || lifecycleFailed }" ok-text="保存"
      @ok="handleSaveInsight"
    >
      <label for="closure-lawyer-insight-input" class="closure-insight-label">律师心得（选填）</label>
      <Input.TextArea id="closure-lawyer-insight-input" v-model:value="insightDraft" :rows="6" :maxlength="2000" show-count
        :disabled="savingInsight" class="closure-insight-input" placeholder="请输入案件的办理心得" />
    </Modal>
  </div>
</template>

<style scoped>
.closure-panel { display: grid; min-width: 0; gap: 16px; }
.closure-hint { margin: 0; color: hsl(var(--muted-foreground)); font-size: 13px; }
.closure-panel :deep(.closure-row-actions) { display: flex; flex-wrap: wrap; justify-content: center; }
.closure-insight { min-width: 0; padding: 16px 20px; border: 1px solid hsl(var(--border)); border-radius: 8px; background: hsl(var(--background)); scroll-margin-top: 16px; }
.closure-insight-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 14px; }
.closure-insight-heading h2 { margin: 0; color: hsl(var(--primary)); font-size: 15px; font-weight: 600; }
.closure-insight-label { display: block; margin-bottom: 8px; }
.closure-insight-input { display: flow-root; }
.closure-insight-content { min-height: 24px; color: hsl(var(--foreground)); line-height: 1.8; white-space: pre-wrap; overflow-wrap: anywhere; }
@media (max-width: 640px) {
  .closure-insight { padding: 12px; }
}
</style>
