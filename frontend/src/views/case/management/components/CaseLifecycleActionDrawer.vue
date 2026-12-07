<script setup lang="ts">
import type { CaseLifecycleAction } from '#/api/case/management';

import { ref } from 'vue';
import { useVbenDrawer } from '@vben/common-ui';
import { Alert, Descriptions, DescriptionsItem, message } from 'ant-design-vue';

import { executeCaseLifecycleAction } from '#/api/case/management';

const props = defineProps<{ caseId: string; caseTitle: string; revision: number }>();
const emit = defineEmits<{ saved: []; busy: [value: boolean] }>();
const action = ref<CaseLifecycleAction>();
const submitting = ref(false);
let requestRevision = 0;
const description = '请确认本案结案资料已准备完整，提交后进入结案审核。';
const [Drawer, drawer] = useVbenDrawer({
  zIndex: 1100,
  class: 'w-full md:w-[50vw]! md:max-w-none!',
  confirmText: '确认提交',
  closeOnClickModal: true,
  onConfirm: handleSubmit,
});

function open(value: CaseLifecycleAction) {
  if (submitting.value || !value.enabled || value.actionCode !== 'closure_submit') return;
  action.value = { ...value };
  requestRevision = props.revision;
  drawer.setState({ title: value.title }).open();
}

async function handleSubmit() {
  if (!action.value || submitting.value) return;
  submitting.value = true;
  drawer.lock();
  emit('busy', true);
  try {
    await executeCaseLifecycleAction({
      caseId: props.caseId,
      revision: requestRevision,
      actionCode: action.value.actionCode,
      idempotencyKey: `${props.caseId}:${action.value.actionCode}:${requestRevision}`,
    });
    message.success(`${action.value.title}已完成`);
    await drawer.close();
    emit('saved');
  } finally {
    drawer.unlock();
    submitting.value = false;
    emit('busy', false);
  }
}

defineExpose({ open });
</script>

<template>
  <Drawer>
    <div class="action-content">
      <h3 class="case-title">{{ caseTitle }}</h3>
      <Alert type="info" show-icon :message="description" />
      <Descriptions bordered :column="1">
        <DescriptionsItem label="操作">{{ action?.title }}</DescriptionsItem>
      </Descriptions>
    </div>
  </Drawer>
</template>

<style scoped>
.action-content { display: grid; gap: 20px; width: 100%; max-width: 660px; margin: 0 auto; padding: 16px 4px; }
.case-title { margin: 0; font-size: 16px; font-weight: 600; text-align: left; overflow-wrap: anywhere; }
</style>
