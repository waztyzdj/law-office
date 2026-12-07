<script setup lang="ts">
import type { CaseWorkRecord, CaseWorkRecordMaterial, SaveCaseWorkRecordRequest } from '#/api/case/work-record';

import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useVbenDrawer } from '@vben/common-ui';
import { FileTextOutlined, PlusOutlined } from '@ant-design/icons-vue';
import { downloadFileFromBlob } from '@vben/utils';
import { Button, DatePicker, Form, FormItem, Input, Modal, Upload, message } from 'ant-design-vue';
import dayjs from 'dayjs';

import { cleanFormPayload } from '#/adapter/form';
import { downloadCaseFile } from '#/api/case/management';
import { saveCaseWorkRecord } from '#/api/case/work-record';

interface PendingMaterial {
  key: number;
  file: File;
}

const props = defineProps<{ caseId: string; caseTitle?: string; canAdd: boolean; disabled?: boolean }>();
const emit = defineEmits<{ saved: []; busy: [value: boolean]; opened: [value: boolean] }>();
const visible = ref(false);
const submitting = ref(false);
const readonly = ref(false);
const record = ref<CaseWorkRecord>();
const workDate = ref<string>();
const content = ref('');
const materials = ref<CaseWorkRecordMaterial[]>([]);
const pending = ref<PendingMaterial[]>([]);
const downloadingIds = ref<string[]>([]);
const locked = computed(() => !!props.disabled || submitting.value);
const canSave = computed(() => !readonly.value && (record.value ? record.value.canEdit : props.canAdd));
const title = computed(() => record.value ? '编辑办案记录' : '添加办案记录');
const uploadExtensions = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'png', 'jpg', 'jpeg'];
const uploadAccept = uploadExtensions.map((extension) => `.${extension}`).join(',');
const getPopupContainer = (trigger: HTMLElement) => trigger.parentElement ?? trigger;
let nextKey = 0;
let invocation = 0;
let active = true;

const [Drawer, drawer] = useVbenDrawer({
  title: '查看办案记录', zIndex: 1100, class: 'w-full md:w-[50vw]! md:max-w-none!',
  closeOnClickModal: true, showConfirmButton: false,
  onOpenChange: (open) => {
    if (!open) invocation++;
    emit('opened', open);
  },
});

function open(value?: CaseWorkRecord, viewOnly = false) {
  if (locked.value || !props.caseId || (!value && !props.canAdd)) return;
  if (value && value.caseId !== props.caseId) return;
  invocation++;
  record.value = value ? { ...value } : undefined;
  readonly.value = !!value && (viewOnly || !value.canEdit);
  workDate.value = value?.workDate;
  content.value = value?.content ?? '';
  materials.value = value?.materials.map((file) => ({ ...file })) ?? [];
  pending.value = [];
  if (readonly.value) {
    drawer.open();
  } else {
    visible.value = true;
    emit('opened', true);
  }
}

function close() {
  if (submitting.value) return;
  visible.value = false;
  pending.value = [];
  emit('opened', false);
}

function handleSelectFile(file: File) {
  if (locked.value || !canSave.value) return false;
  const extension = file.name.split('.').pop()?.toLowerCase();
  if (!extension || !uploadExtensions.includes(extension)) {
    message.warning('请选择 PDF、Word、Excel、PNG 或 JPG 文件');
    return false;
  }
  if (file.size === 0 || file.size > 10 * 1024 * 1024) {
    message.warning(file.size === 0 ? '不能上传空文件' : '单个材料不能超过 10 MB');
    return false;
  }
  pending.value.push({ key: ++nextKey, file });
  return false;
}

function handleRemoveMaterial(relationId: string) {
  if (locked.value || !canSave.value) return;
  materials.value = materials.value.filter((file) => file.relationId !== relationId);
}

function handleRemovePending(key: number) {
  if (locked.value || !canSave.value) return;
  pending.value = pending.value.filter((item) => item.key !== key);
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

async function handleSave() {
  if (locked.value || !canSave.value || !props.caseId) return;
  const date = workDate.value;
  if (!date || !/^\d{4}-\d{2}-\d{2}$/.test(date) || dayjs(date).format('YYYY-MM-DD') !== date) {
    message.warning('请选择有效的工作时间');
    return;
  }
  const text = content.value.trim();
  if (!text || text.length > 5000) {
    message.warning(text ? '工作内容最多填写 5000 个字符' : '请填写工作内容');
    return;
  }
  const current = invocation;
  submitting.value = true;
  emit('busy', true);
  try {
    await saveCaseWorkRecord(cleanFormPayload<SaveCaseWorkRecordRequest>({
      id: record.value?.id,
      caseId: props.caseId,
      revision: record.value?.revision,
      workDate: date,
      content: text,
      retainedRelationIds: materials.value.map((file) => file.relationId),
    }), pending.value.map((item) => item.file));
    if (!active || current !== invocation) return;
    visible.value = false;
    pending.value = [];
    emit('opened', false);
    message.success('办案记录已保存');
    emit('saved');
  } finally {
    if (active && current === invocation) {
      submitting.value = false;
      emit('busy', false);
    }
  }
}

watch(() => props.caseId, () => {
  invocation++;
  submitting.value = false;
  visible.value = false;
  void drawer.close();
  pending.value = [];
  emit('busy', false);
  emit('opened', false);
});
onBeforeUnmount(() => {
  active = false;
  invocation++;
  emit('busy', false);
  emit('opened', false);
});
defineExpose({ open });
</script>

<template>
  <Modal
    :open="visible" :title="title" :width="720" :z-index="1100"
    :confirm-loading="submitting" :closable="!submitting" :mask-closable="!submitting"
    :keyboard="!submitting" :cancel-button-props="{ disabled: submitting }"
    :ok-button-props="{ disabled: locked || !canSave }"
    ok-text="保存" cancel-text="取消" @ok="handleSave" @cancel="close"
  >
    <Form layout="horizontal" class="work-record-form" :disabled="locked">
      <FormItem label="工作时间" required>
        <DatePicker v-model:value="workDate" value-format="YYYY-MM-DD" format="YYYY-MM-DD"
          :get-popup-container="getPopupContainer" :popup-style="{ zIndex: 1110 }"
          placeholder="请选择工作时间" class="work-date" />
      </FormItem>
      <FormItem label="工作内容" required>
        <Input.TextArea v-model:value="content" :rows="6" :maxlength="5000" show-count
          placeholder="请输入工作内容" class="content-input" />
      </FormItem>
      <FormItem label="材料">
        <Upload :accept="uploadAccept" multiple :show-upload-list="false" :disabled="locked || !canSave"
          :before-upload="handleSelectFile">
          <Button type="primary" ghost :disabled="locked || !canSave"><PlusOutlined />添加材料</Button>
        </Upload>
        <p class="material-hint">材料为选填，支持 PDF、Word、Excel、PNG、JPG，单个文件不超过 10 MB。保存后上传。</p>
        <ul v-if="materials.length || pending.length" class="material-list">
          <li v-for="file in materials" :key="file.relationId" class="material-item">
            <span class="material-name">{{ file.fileNo }} {{ file.fileName }}</span>
            <Button type="link" :loading="downloadingIds.includes(file.fileId)" @click="handleDownload(file)">下载</Button>
            <Button type="link" danger :disabled="locked || !canSave"
              @click="handleRemoveMaterial(file.relationId)">移除</Button>
          </li>
          <li v-for="item in pending" :key="item.key" class="material-item">
            <span class="material-name">{{ item.file.name }}<span class="pending-label">（待保存）</span></span>
            <Button type="link" danger :disabled="locked || !canSave" @click="handleRemovePending(item.key)">移除</Button>
          </li>
        </ul>
      </FormItem>
    </Form>
  </Modal>
  <Drawer>
    <div class="work-record-view">
      <h3 v-if="caseTitle" class="case-title">{{ caseTitle }}</h3>
      <div class="record-meta">
        <div class="record-meta-item">
          <span class="record-label">工作时间</span>
          <time class="record-date-value">{{ workDate }}</time>
        </div>
        <div v-if="record?.creatorName" class="record-meta-item">
          <span class="record-label">添加人员</span>
          <span class="record-meta-value">{{ record.creatorName }}</span>
        </div>
      </div>
      <section class="record-section" aria-labelledby="work-record-content-title">
        <h3 id="work-record-content-title" class="record-section-title">工作内容</h3>
        <div class="record-content">{{ content }}</div>
      </section>
      <section class="record-section" aria-labelledby="work-record-materials-title">
        <div class="record-materials-heading">
          <h3 id="work-record-materials-title" class="record-section-title">相关材料</h3>
          <span class="record-material-count">{{ materials.length }} 份</span>
        </div>
        <ul v-if="materials.length" class="record-material-list">
          <li v-for="file in materials" :key="file.relationId" class="record-material">
            <FileTextOutlined class="record-file-icon" aria-hidden="true" />
            <div class="record-file-info">
              <strong class="record-file-name">{{ file.fileName }}</strong>
              <span v-if="file.fileNo" class="record-file-number">{{ file.fileNo }}</span>
            </div>
            <Button type="primary" ghost size="small" :loading="downloadingIds.includes(file.fileId)"
              @click="handleDownload(file)">下载</Button>
          </li>
        </ul>
        <div v-else class="record-empty-materials">暂无材料</div>
      </section>
    </div>
  </Drawer>
</template>

<style scoped>
.work-record-form { max-height: 65vh; padding: 12px 4px 0; overflow-y: auto; }
.work-record-form :deep(.ant-form-item-label) { flex: 0 0 96px; max-width: 96px; }
.work-record-form :deep(.ant-form-item-control) { flex: 1 1 0; min-width: 0; }
.work-record-view { display: grid; gap: 20px; width: 100%; max-width: 760px; margin: 0 auto; padding: 16px 4px; overflow-y: auto; overflow-wrap: anywhere; }
.case-title { margin: 0; font-size: 16px; font-weight: 600; text-align: left; overflow-wrap: anywhere; }
.record-meta { display: flex; flex-wrap: wrap; gap: 18px 40px; padding: 14px 16px; border: 1px solid hsl(var(--border)); border-radius: 8px; background: hsl(var(--muted) / 30%); }
.record-meta-item { display: flex; align-items: baseline; gap: 14px; }
.record-label { flex: none; color: hsl(var(--muted-foreground)); font-size: 13px; }
.record-meta-value { color: hsl(var(--foreground)); font-size: 14px; font-weight: 500; }
.record-date-value { color: hsl(var(--foreground)); font-size: 14px; font-weight: 500; font-variant-numeric: tabular-nums; }
.record-section { margin-top: 22px; }
.record-section-title { margin: 0; color: hsl(var(--foreground)); font-size: 14px; font-weight: 600; line-height: 1.5; }
.record-content { margin-top: 10px; padding: 14px 16px; border: 1px solid hsl(var(--border)); border-radius: 8px; background: hsl(var(--muted) / 20%); color: hsl(var(--foreground)); line-height: 1.8; white-space: pre-wrap; overflow-wrap: anywhere; }
.record-materials-heading { display: flex; align-items: center; gap: 8px; }
.record-material-count { color: hsl(var(--muted-foreground)); font-size: 12px; }
.record-material-list { display: grid; justify-items: start; gap: 8px; margin: 10px 0 0; padding: 0; list-style: none; }
.record-material { display: flex; align-items: center; gap: 12px; width: fit-content; max-width: 100%; min-width: 0; padding: 12px 14px; border: 1px solid hsl(var(--border)); border-radius: 8px; background: hsl(var(--muted) / 20%); }
.record-file-icon { flex: none; color: hsl(var(--primary)); font-size: 18px; }
.record-file-info { display: grid; flex: 0 1 auto; min-width: 0; max-width: 560px; gap: 3px; }
.record-file-name { overflow-wrap: anywhere; font-size: 13px; font-weight: 500; }
.record-file-number { color: hsl(var(--muted-foreground)); font-size: 12px; font-variant-numeric: tabular-nums; }
.record-empty-materials { margin-top: 10px; padding: 18px; border: 1px dashed hsl(var(--border)); border-radius: 8px; color: hsl(var(--muted-foreground)); text-align: center; }
.work-date { width: 252px; max-width: 100%; }
.full-width { width: 100%; }
.content-input { display: flow-root; }
.material-hint { margin: 8px 0 0; color: hsl(var(--muted-foreground)); font-size: 13px; }
.material-list { margin: 10px 0 0; padding: 0; list-style: none; }
.material-item { display: flex; align-items: baseline; gap: 4px; padding: 4px 0; }
.material-name { flex: 1; min-width: 0; overflow-wrap: anywhere; }
.pending-label { color: hsl(var(--muted-foreground)); font-size: 13px; }
.material-item :deep(.ant-btn) { flex: none; padding-inline: 6px; }
@media (max-width: 480px) {
  .work-record-form :deep(.ant-form-item-label) { flex: 0 0 88px; max-width: 88px; }
  .work-date { width: 100%; }
  .record-meta { flex-direction: column; gap: 8px; }
  .record-meta-item { gap: 12px; }
  .record-material { gap: 8px; padding: 10px; }
  .record-file-info { max-width: calc(100vw - 150px); }
  .record-material :deep(.ant-btn) { flex: none; }
}
</style>
