<script setup lang="ts">
import type { TableColumnsType } from 'ant-design-vue';
import type { CaseOpinion } from '#/api/case/management';

import { computed, ref } from 'vue';
import { Button, Input, Modal, message } from 'ant-design-vue';

import { saveCaseOpinion } from '#/api/case/management';
import CaseRelatedTable from './CaseRelatedTable.vue';

const props = defineProps<{
  id: string;
  caseId: string;
  revision: number;
  title: string;
  opinionType: 'risk' | 'finance';
  opinion?: CaseOpinion;
  canEdit: boolean;
  loading: boolean;
  error?: string;
}>();
const emit = defineEmits<{ saved: []; retry: [] }>();
const editing = ref(false);
const submitting = ref(false);
const draft = ref('');
const rows = computed(() => props.opinion ? [{ key: props.opinionType, ...props.opinion }] : []);
const columns: TableColumnsType<CaseOpinion & { key: string }> = [
  { title: '意见', dataIndex: 'opinion', width: 440, align: 'left' },
  { title: '姓名', dataIndex: 'name', width: 140, align: 'left' },
  { title: '时间', dataIndex: 'time', width: 180, align: 'center', customRender: ({ text }) => text?.replace('T', ' ') ?? '' },
];

function handleEdit() {
  if (!props.canEdit || props.loading || props.error || submitting.value) return;
  draft.value = props.opinion?.opinion ?? '';
  editing.value = true;
}
async function handleSave() {
  const opinion = draft.value.trim();
  if (submitting.value || !props.canEdit) return;
  if (!opinion) {
    message.warning('请填写意见');
    return;
  }
  if (opinion.length > 2000) {
    message.warning('意见最多填写 2000 个字符');
    return;
  }
  submitting.value = true;
  try {
    await saveCaseOpinion({ caseId: props.caseId, revision: props.revision, opinionType: props.opinionType, opinion });
    editing.value = false;
    message.success(`${props.title}已保存`);
    emit('saved');
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <CaseRelatedTable
    :id="id" :title="title" :rows="rows" :columns="columns" :loading="loading"
    :error="error" :min-width="760" @retry="emit('retry')"
  >
    <template #actions>
      <Button v-if="canEdit" type="primary" ghost :disabled="loading || !!error" @click="handleEdit">
        {{ opinion ? '修改意见' : '填写意见' }}
      </Button>
    </template>
  </CaseRelatedTable>
  <Modal
    v-model:open="editing" :title="title" :z-index="1100" :width="600"
    :confirm-loading="submitting" :closable="!submitting" :mask-closable="!submitting"
    :keyboard="!submitting" :cancel-button-props="{ disabled: submitting }" ok-text="保存"
    @ok="handleSave"
  >
    <label :for="`${id}-input`" class="opinion-label">意见</label>
    <Input.TextArea :id="`${id}-input`" class="opinion-input" v-model:value="draft" :rows="5" :maxlength="2000" show-count :disabled="submitting" placeholder="请输入意见" />
    <p class="opinion-hint">姓名和时间在保存后由系统记录。</p>
  </Modal>
</template>

<style scoped>
.opinion-label { display: block; margin-bottom: 8px; }
/* 让字数统计参与高度计算，提示文字和底部按钮按正常文档流排列。 */
.opinion-input { display: flow-root; }
.opinion-hint { margin: 20px 0 0; color: hsl(var(--muted-foreground)); font-size: 13px; }
</style>
