<script setup lang="ts">
import type { TableColumnsType } from 'ant-design-vue';
import type { CaseContractDetail, CaseContractFile } from '#/api/case/contract';

import { computed, h, nextTick, ref } from 'vue';
import { DownloadOutlined, UploadOutlined } from '@ant-design/icons-vue';
import { downloadFileFromBlob } from '@vben/utils';
import { Alert, Button, Input, Modal, Tag, Upload, message } from 'ant-design-vue';

import { approveCaseContract, rejectCaseContract, submitCaseContract, uploadCaseContract } from '#/api/case/contract';
import { downloadCaseFile } from '#/api/case/management';
import CaseRelatedTable from './CaseRelatedTable.vue';

const props = defineProps<{
  detail?: CaseContractDetail;
  loading: boolean;
  error?: string;
  disabled: boolean;
  readOnly?: boolean;
  canApply: boolean;
}>();
const emit = defineEmits<{ changed: []; retry: []; busy: [busy: boolean]; apply: [contractId: string]; applications: [contractId: string] }>();
const uploading = ref(false);
const downloadingIds = ref<string[]>([]);
const reviewing = ref(false);
const approvalOpen = ref(false);
const reviewResult = ref<'approve' | 'reject'>('approve');
const confirmingUpload = ref(false);
const submitting = ref(false);
const confirmingSubmission = ref(false);
const comment = ref('');
const locked = computed(() => props.disabled || props.loading || !!props.error || !!uploading.value || confirmingUpload.value || confirmingSubmission.value || reviewing.value || submitting.value);
const canReview = computed(() => reviewResult.value === 'reject' ? props.detail?.canReject : props.detail?.canApprove);
const replacingFormal = computed(() => props.detail?.formalContracts.some((file) => file.contractStatus === 'pending') ?? false);
const rows = computed(() => (props.detail?.formalContracts ?? []).map((file) => ({ ...file, key: file.id })));
const statusLabels: Record<string, string> = {
  draft: '待提交', pending: '待审核', approved: '已通过', rejected: '已退回',
  changing: '变更中', terminating: '解除中', effective: '已生效', terminated: '已解除',
};
const columns: TableColumnsType<CaseContractFile & { key: string }> = [
  { title: '编号', dataIndex: 'fileNo', width: 190, align: 'left', ellipsis: true },
  { title: '文件名称', dataIndex: 'fileName', width: 340, align: 'left', ellipsis: true },
  { title: '上传人', dataIndex: 'applicantName', width: 140, align: 'left' },
  { title: '上传时间', dataIndex: 'appliedAt', width: 180, align: 'center',
    customRender: ({ text }) => typeof text === 'string' ? text.replace('T', ' ') : '' },
  { title: '状态', dataIndex: 'contractStatus', width: 110, align: 'center',
    customRender: ({ record }) => h(Tag, { color: ['approved', 'effective', 'terminated'].includes(record.contractStatus)
      ? 'success' : record.contractStatus === 'rejected' ? 'error' : 'processing' },
      () => statusLabels[record.contractStatus] || record.contractStatus) },
  { title: '操作', key: 'action', fixed: 'right', width: 190, align: 'center',
    customRender: ({ record }) => ['approved', 'effective', 'terminated'].includes(record.contractStatus)
      ? h('div', { class: 'contract-row-actions' }, [
        ...(props.canApply && !props.readOnly ? [h(Button, { type: 'link', size: 'small', disabled: !record.fileId || locked.value,
          onClick: () => emit('apply', record.id) }, () => '申请合同')] : []),
        h(Button, { type: 'link', size: 'small', disabled: locked.value,
          onClick: () => emit('applications', record.id) }, () => '申请记录'),
      ])
      : h(Button, {
      type: 'link', size: 'small', disabled: !record.fileId || locked.value,
      loading: !!record.fileId && downloadingIds.value.includes(record.fileId), onClick: () => handleDownload(record),
    }, { icon: () => h(DownloadOutlined), default: () => '下载' }) },
];

async function handleUpload(file: File) {
  if (locked.value || props.readOnly || !props.detail?.canUploadFormal) return false;
  if (!file.name.toLowerCase().endsWith('.pdf')) {
    message.warning('请选择 PDF 格式的正式合同');
    return false;
  }
  if (file.size === 0 || file.size > 20 * 1024 * 1024) {
    message.warning(file.size === 0 ? '不能上传空文件' : '合同文件上限为 20 MB');
    return false;
  }
  const replacing = replacingFormal.value;
  if (replacing) {
    confirmingUpload.value = true;
    emit('busy', true);
    try {
      const confirmed = await new Promise<boolean>((resolve) => {
        Modal.confirm({
          title: '确认覆盖正式合同？',
          content: '本轮只能保留一份正式合同。重新上传将覆盖本轮已有正式合同，是否继续？',
          zIndex: 1100,
          okText: '确认覆盖',
          cancelText: '取消',
          onOk: () => resolve(true),
          onCancel: () => resolve(false),
        });
      });
      if (!confirmed) return false;
    } finally {
      confirmingUpload.value = false;
      emit('busy', false);
    }
    await nextTick();
    if (locked.value || !props.detail?.canUploadFormal) return false;
  }
  uploading.value = true;
  emit('busy', true);
  try {
    await uploadCaseContract({ caseId: props.detail.caseId, revision: props.detail.revision, contractType: 'formal', file });
    message.success(replacing ? '正式合同已覆盖' : '正式合同已上传，请确认合同审核结果');
    emit('changed');
  } finally {
    uploading.value = false;
    emit('busy', false);
  }
  return false;
}

async function handleDownload(file: CaseContractFile) {
  if (locked.value || !file.fileId || downloadingIds.value.includes(file.fileId)) return;
  downloadingIds.value = [...downloadingIds.value, file.fileId];
  try {
    await downloadFileFromBlob({ source: await downloadCaseFile(file.fileId), fileName: file.fileName });
  } finally {
    downloadingIds.value = downloadingIds.value.filter((id) => id !== file.fileId);
  }
}

function openApproval() {
  if (locked.value || !props.detail?.canApprove) return;
  reviewResult.value = 'approve';
  comment.value = '';
  approvalOpen.value = true;
}
function openRejection() {
  if (locked.value || !props.detail?.canReject) return;
  reviewResult.value = 'reject';
  comment.value = '';
  approvalOpen.value = true;
}
function openSubmission() {
  if (locked.value || !props.detail?.canSubmit) return;
  confirmingSubmission.value = true;
  Modal.confirm({
    title: '提交风控审核',
    content: '确认将本案提交给风控主管审核合同吗？',
    okText: '确认提交',
    cancelText: '取消',
    zIndex: 1100,
    onOk: async () => {
      confirmingSubmission.value = false;
      await handleSubmit();
    },
    onCancel: () => {
      confirmingSubmission.value = false;
    },
  });
}
async function handleSubmit() {
  if (props.disabled || props.loading || !!props.error || !!uploading.value || reviewing.value || submitting.value || !props.detail?.canSubmit) return;
  submitting.value = true;
  emit('busy', true);
  try {
    await submitCaseContract({ caseId: props.detail.caseId, revision: props.detail.revision });
    message.success('合同已提交风控审核');
    emit('changed');
  } finally {
    submitting.value = false;
    emit('busy', false);
  }
}
async function handleReview() {
  if (locked.value || !props.detail || !canReview.value) return;
  const opinion = comment.value.trim();
  const rejected = reviewResult.value === 'reject';
  if (rejected && !opinion) {
    message.warning('请填写退回原因');
    return;
  }
  if (opinion.length > 2000) {
    message.warning('审核意见最多填写 2000 个字符');
    return;
  }
  reviewing.value = true;
  emit('busy', true);
  try {
    const request = { caseId: props.detail.caseId, revision: props.detail.revision, comment: opinion };
    if (rejected) await rejectCaseContract(request);
    else await approveCaseContract({ ...request, comment: opinion || undefined });
    approvalOpen.value = false;
    message.success(rejected ? '合同审核已退回，主办律师可重新提交风控审核' : '合同审核已通过，进入结案审核阶段');
    emit('changed');
  } finally {
    reviewing.value = false;
    emit('busy', false);
  }
}
defineExpose({ openApproval, openRejection, openSubmission });
</script>

<template>
  <div class="contract-panel">
    <CaseRelatedTable
      id="case-formal-contracts" title="正式合同"
      :rows="rows" :columns="columns" :loading="loading || uploading"
      :error="error" :min-width="1150" @retry="emit('retry')"
    >
      <template #actions>
        <Upload
          v-if="!readOnly && detail?.canUploadFormal" accept=".pdf,application/pdf" :show-upload-list="false" :disabled="locked"
          :before-upload="handleUpload"
        >
          <Button type="primary" ghost :disabled="locked" :loading="uploading">
            <template #icon><UploadOutlined /></template>
            {{ replacingFormal ? '重新上传正式合同（PDF）' : '上传正式合同（PDF）' }}
          </Button>
        </Upload>
      </template>
    </CaseRelatedTable>
    <Modal
      v-model:open="approvalOpen" :title="reviewResult === 'reject' ? '合同审核退回' : '合同审核通过'" :z-index="1100" :width="600"
      :confirm-loading="reviewing" :closable="!reviewing" :mask-closable="!reviewing"
      :keyboard="!reviewing" :cancel-button-props="{ disabled: reviewing }"
      :ok-text="reviewResult === 'reject' ? '确认退回' : '确认通过'"
      :ok-button-props="{ danger: reviewResult === 'reject', disabled: !canReview || loading || !!error }"
      @ok="handleReview"
    >
      <Alert :type="reviewResult === 'reject' ? 'warning' : 'info'" show-icon class="mb-4"
        :message="reviewResult === 'reject' ? '退回后结束本轮合同审核，主办律师可重新提交风控审核。' : '请确认正式合同已完成盖章。审核通过后，案件进入结案审核阶段。'" />
      <label for="case-contract-review-comment" class="contract-label">{{ reviewResult === 'reject' ? '退回原因（必填）' : '审核意见' }}</label>
      <Input.TextArea id="case-contract-review-comment" v-model:value="comment" :rows="4" :maxlength="2000" show-count
        :disabled="reviewing" :aria-required="reviewResult === 'reject'"
        :placeholder="reviewResult === 'reject' ? '请填写退回原因' : '请输入审核意见'" class="contract-comment-input" />
    </Modal>
  </div>
</template>

<style scoped>
.contract-panel { display: grid; min-width: 0; gap: 16px; scroll-margin-top: 16px; }
.contract-label { display: block; margin-bottom: 8px; }
.contract-comment-input { display: flow-root; }
.contract-panel :deep(.contract-row-actions) { display: flex; flex-wrap: wrap; justify-content: center; }
</style>
