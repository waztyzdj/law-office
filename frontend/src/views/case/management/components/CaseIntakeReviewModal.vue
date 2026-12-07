<script setup lang="ts">
import { computed, ref } from 'vue';
import { Alert, Input, Modal, message } from 'ant-design-vue';

import { reviewCaseIntake } from '#/api/case/management';

const props = defineProps<{ caseId: string; revision: number; canReview: boolean }>();
const emit = defineEmits<{ saved: [] }>();
const opened = ref(false);
const submitting = ref(false);
const result = ref<'approve' | 'reject'>('approve');
const comment = ref('');
const title = computed(() => result.value === 'approve' ? '风控审核通过' : '风控审核退回');

function open(reviewResult: 'approve' | 'reject') {
  if (submitting.value || !props.canReview) return;
  result.value = reviewResult;
  comment.value = '';
  opened.value = true;
}
async function handleConfirm() {
  if (submitting.value || !props.canReview) return;
  const opinion = comment.value.trim();
  if (result.value === 'reject' && !opinion) {
    message.warning('请填写退回意见');
    return;
  }
  if (opinion.length > 2000) {
    message.warning('审核意见最多填写 2000 个字符');
    return;
  }
  submitting.value = true;
  try {
    await reviewCaseIntake({ caseId: props.caseId, revision: props.revision, result: result.value, comment: opinion || undefined });
    opened.value = false;
    message.success(result.value === 'approve' ? '风控审核已通过' : '已退回收案，可修改后重新提交');
    emit('saved');
  } finally {
    submitting.value = false;
  }
}
defineExpose({ open });
</script>

<template>
  <Modal
    v-model:open="opened" :title="title" :z-index="1100" :width="600"
    :confirm-loading="submitting" :closable="!submitting" :mask-closable="!submitting"
    :keyboard="!submitting" :cancel-button-props="{ disabled: submitting }"
    :ok-text="result === 'approve' ? '确认通过' : '确认退回'" @ok="handleConfirm"
  >
    <Alert
      :type="result === 'approve' ? 'info' : 'warning'" show-icon class="mb-4"
      :message="result === 'approve' ? '审核通过后完成成案审核阶段，进入合同阶段。' : '审核退回后，可修改案件和收案资料并重新提交风控审核。'"
    />
    <label for="case-intake-review-comment" class="review-label">{{ result === 'reject' ? '退回意见（必填）' : '审核意见' }}</label>
    <Input.TextArea id="case-intake-review-comment" class="review-comment-input" v-model:value="comment" :rows="5" :maxlength="2000" show-count :disabled="submitting" placeholder="请输入审核意见" />
  </Modal>
</template>

<style scoped>
.review-label { display: block; margin-bottom: 8px; }
/* 包含 show-count 的浮动统计，避免其侵入弹窗底部按钮区域。 */
.review-comment-input { display: flow-root; }
</style>
