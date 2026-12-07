<script setup lang="ts">
import type { CaseFile, Change } from '#/api/case/management';
import { ref, watch } from 'vue';
import { downloadFileFromBlob } from '@vben/utils';
import {
  Alert,
  Button,
  Empty,
  Popconfirm,
  Select,
  Space,
  Spin,
  Upload,
  message,
} from 'ant-design-vue';
import {
  downloadCaseFile,
  downloadPartyTemplate,
  importParties,
  listCaseFiles,
  removeCaseFile,
  uploadCaseFile,
} from '#/api/case/management';
import { options, purposes } from '../constants';

const props = defineProps<{
  record: Change;
  canUpload: boolean;
  canImport: boolean;
}>();
const emit = defineEmits<{ imported: [] }>();
const files = ref<CaseFile[]>([]);
const purpose = ref('other'),
  busy = ref(false),
  loading = ref(false),
  failed = ref(false);
let version = 0;
async function refresh() {
  const token = ++version;
  loading.value = true;
  failed.value = false;
  try {
    const rows = await listCaseFiles(props.record.id);
    if (token === version) files.value = rows;
  } catch {
    if (token === version) failed.value = true;
  } finally {
    if (token === version) loading.value = false;
  }
}
watch(() => props.record.id, refresh, { immediate: true });
async function run(fn: () => Promise<void>) {
  if (busy.value) return;
  busy.value = true;
  try {
    await fn();
  } finally {
    busy.value = false;
  }
}
async function upload(file: File, asImport: boolean) {
  await run(async () => {
    if (file.size > (asImport ? 5 : 20) * 1024 * 1024) {
      message.warning(asImport ? '导入文件上限为 5 MB' : '附件上限为 20 MB');
      return;
    }
    if (asImport) {
      await importParties(props.record, file);
      emit('imported');
      message.success('当事人已导入');
    } else {
      await uploadCaseFile(props.record.id, file, purpose.value);
      message.success('附件已上传');
      await refresh();
    }
  });
  return false;
}
async function download(file?: CaseFile) {
  await run(async () =>
    downloadFileFromBlob({
      source: file
        ? await downloadCaseFile(file.fileId)
        : await downloadPartyTemplate(),
      fileName: file?.fileName || '案件当事人导入模板.xlsx',
    }),
  );
}
async function remove(id: string) {
  await run(async () => {
    await removeCaseFile(id);
    await refresh();
  });
}
</script>
<template>
  <Space wrap class="mb-4">
    <template v-if="canUpload">
      <Select
        v-model:value="purpose"
        :options="options(purposes)"
        aria-label="附件用途"
        class="w-40"
      />
      <Upload
        :disabled="busy"
        :show-upload-list="false"
        :before-upload="(f) => upload(f, false)"
      >
        <Button :disabled="busy">上传附件</Button>
      </Upload>
    </template>
    <template v-if="canImport">
      <Button :disabled="busy" @click="download()">下载当事人模板</Button>
      <Upload
        accept=".xls,.xlsx"
        :show-upload-list="false"
        :disabled="busy"
        :before-upload="(f) => upload(f, true)"
      >
        <Button :disabled="busy">导入当事人</Button>
      </Upload>
    </template>
  </Space>
  <Spin :spinning="loading || busy">
    <Alert v-if="failed" type="error" message="附件加载失败">
      <template #action>
        <Button size="small" @click="refresh">重试</Button>
      </template>
    </Alert>
    <Empty
      v-else-if="!files.length"
      :image="Empty.PRESENTED_IMAGE_SIMPLE"
      description="暂无附件"
    />
    <div v-for="file in files" v-else :key="file.relationId" class="file">
      <span class="file-number">编号：{{ file.fileNo }}</span>
      <strong>{{ file.fileName }}</strong>
      <span>{{ purposes[file.bizPurpose || ''] || file.bizPurpose }}</span>
      <span>{{ file.createBy }} {{ file.createTime }}</span>
      <Button type="link" :disabled="busy" @click="download(file)">下载</Button>
      <Popconfirm
        v-if="canUpload"
        title="移除该案件附件？"
        @confirm="remove(file.relationId)"
      >
        <Button type="link" danger :disabled="busy">移除</Button>
      </Popconfirm>
    </div>
  </Spin>
</template>
<style scoped>
.file {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  padding: 12px 0;
  border-bottom: 1px solid var(--ant-color-border-secondary, #eee);
}
.file strong {
  overflow-wrap: anywhere;
}
.file-number {
  min-width: 170px;
  overflow-wrap: anywhere;
  font-variant-numeric: tabular-nums;
}
.file span {
  font-size: 13px;
  color: var(--ant-color-text-secondary, #64748b);
}
</style>
