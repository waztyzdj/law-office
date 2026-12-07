<script setup lang="ts">
import type { CaseFinanceDetail } from '#/api/case/finance';

import { computed, ref } from 'vue';
import { useVbenDrawer } from '@vben/common-ui';
import { Alert, Button, Form, FormItem, InputNumber, Select, message } from 'ant-design-vue';

import { submitCaseReceipt } from '#/api/case/finance';

const props = defineProps<{ detail?: CaseFinanceDetail; caseTitle: string }>();
const emit = defineEmits<{ saved: []; busy: [value: boolean] }>();
const submitting = ref(false);
const amount = ref<number | undefined>();
let idempotencyKey = '';
const remaining = computed(() => {
  if (!props.detail) return 0;
  return Math.max(0, Math.round((props.detail.summary.cumulativeReceivable
    - props.detail.summary.cumulativeReceived
    - props.detail.pendingReceipts.reduce((total, row) => total + Number(row.amount), 0)) * 100) / 100);
});
const [Drawer, drawer] = useVbenDrawer({
  title: '费用收取',
  zIndex: 1100,
  class: 'w-full md:w-[50vw]! md:max-w-none!',
  closeOnClickModal: true,
  showConfirmButton: false,
});
function open() {
  if (submitting.value || !props.detail?.canSubmitReceipt || remaining.value <= 0) return;
  amount.value = remaining.value;
  idempotencyKey = `receipt:${crypto.getRandomValues(new Uint32Array(4)).join('-')}`;
  drawer.open();
}
async function handleSubmit() {
  if (submitting.value || !props.detail?.canSubmitReceipt) return;
  const value = amount.value;
  if (value == null || !Number.isFinite(value) || value <= 0
    || value > remaining.value || Math.abs(value * 100 - Math.round(value * 100)) > 0.000001) {
    message.warning('请输入有效收款金额，最多两位小数，且不超过未收及未申请金额');
    return;
  }
  submitting.value = true;
  drawer.lock();
  emit('busy', true);
  try {
    await submitCaseReceipt({
      caseId: props.detail.caseId, revision: props.detail.revision,
      feeType: 'lawyer_fee', amount: value, idempotencyKey,
    });
    await drawer.close();
    message.success('已发起收款，待财务主管确认后入账');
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
    <div class="receipt-form">
    <Alert class="mb-5" type="info" show-icon message="发起后由财务主管确认收款，确认后计入案件财务信息。" />
    <Form v-if="detail" :label-col="{ span: 7 }" :wrapper-col="{ span: 17 }">
      <h3 class="case-title">{{ caseTitle }}</h3>
      <FormItem label="应收律师费"><InputNumber :value="detail.summary.cumulativeReceivable" disabled :controls="false" addon-after="元" class="amount-input" /></FormItem>
      <FormItem label="已收律师费">{{ Number(detail.summary.cumulativeReceived).toFixed(2) }} 元</FormItem>
      <FormItem label="费用类型" required><Select value="lawyer_fee" disabled :options="[{ label: '律师费', value: 'lawyer_fee' }]" /></FormItem>
      <FormItem label="本期收款金额" required>
        <InputNumber v-model:value="amount" :min="0.01" :max="remaining" :precision="2" :controls="false" :disabled="submitting" addon-after="元" class="amount-input" />
        <div class="amount-hint">可发起金额：{{ remaining.toFixed(2) }} 元（已扣除待确认收款）</div>
      </FormItem>
    </Form>
    </div>
    <template #append-footer>
      <Button type="primary" :loading="submitting" :disabled="!detail?.canSubmitReceipt || remaining <= 0" @click="handleSubmit">发起收款</Button>
    </template>
  </Drawer>
</template>

<style scoped>
.amount-input { width: 100%; }
.receipt-form { width: 100%; max-width: 660px; margin: 0 auto; padding: 16px 4px; }
.case-title { margin: 0 0 24px; font-size: 16px; font-weight: 600; text-align: left; overflow-wrap: anywhere; }
.amount-hint { margin-top: 6px; color: hsl(var(--muted-foreground)); font-size: 12px; }
</style>
