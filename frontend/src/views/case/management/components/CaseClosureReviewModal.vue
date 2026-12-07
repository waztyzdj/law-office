<script setup lang="ts">
import { computed, ref } from 'vue';
import { Alert, Input, Modal, message } from 'ant-design-vue';

import { reviewCaseClosure } from '#/api/case/management';

const props = defineProps<{ caseId: string; revision: number; canReview: boolean }>();
const emit = defineEmits<{ saved: [] }>();
const opened = ref(false);
const submitting = ref(false);
const result = ref<'approve' | 'reject'>('approve');
const comment = ref('');
const title = computed(() => result.value === 'approve' ? '结案审核通过' : '结案审核不通过');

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
    message.warning('请填写不通过原因');
    return;
  }
  if (opinion.length > 2000) {
    message.warning('审核意见最多填写 2000 个字符');
    return;
  }
  submitting.value = true;
  try {
    await reviewCaseClosure({
      caseId: props.caseId,
      revision: props.revision,
      result: result.value,
      comment: opinion || undefined,
    });
    opened.value = false;
    message.success(result.value === 'approve' ? '结案审核已通过，案件进入归档阶段' : '结案审核未通过，可补充材料后重新提交');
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
    :ok-text="result === 'approve' ? '确认通过' : '确认不通过'" @ok="handleConfirm"
  >
    <Alert
      :type="result === 'approve' ? 'info' : 'warning'" show-icon class="mb-4"
      :message="result === 'approve' ? '通过后案件进入卷宗归档阶段，业务资料将转为只读。' : '不通过后办理人员可补充资料并重新提交结案审核。'"
    />
    <label for="case-closure-review-comment" class="review-label">{{ result === 'reject' ? '不通过原因（必填）' : '审核意见' }}</label>
    <Input.TextArea
      id="case-closure-review-comment" v-model:value="comment" class="review-comment-input"
      :rows="5" :maxlength="2000" show-count :disabled="submitting"
      :placeholder="result === 'reject' ? '请填写不通过原因' : '请输入审核意见'"
    />
  </Modal>
</template>

<style scoped>
.review-label { display: block; margin-bottom: 8px; }
.review-comment-input { display: flow-root; }
</style>
