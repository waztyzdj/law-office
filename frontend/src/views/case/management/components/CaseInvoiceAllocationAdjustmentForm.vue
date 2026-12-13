<script setup lang="ts">
import type { CaseInvoiceAllocation, CaseInvoiceApplyRequest } from '#/api/case/finance';

import { computed, ref, watch } from 'vue';
import { Alert, Form, FormItem, InputNumber, message } from 'ant-design-vue';

import { invoiceAllocationRoles } from '../constants';

const props = defineProps<{
  allocationMode: CaseInvoiceApplyRequest['allocationMode'];
  allocations: CaseInvoiceAllocation[];
  invoiceAmount: number;
  disabled?: boolean;
}>();
const draft = ref<Array<{ subjectId: string; share?: number }>>([]);
const isRatio = computed(() => props.allocationMode === 'ratio');
const total = computed(() => draft.value.reduce((sum, item) => sum + Number(item.share ?? 0), 0));
const currency = new Intl.NumberFormat('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const balanced = computed(() => isRatio.value
  ? Math.round(total.value * 100) === 10_000
  : toCents(total.value) === toCents(props.invoiceAmount));

watch(() => [props.allocations, props.allocationMode] as const, () => {
  draft.value = props.allocations.map((item) => ({
    subjectId: item.subjectId,
    share: Number(Number(isRatio.value ? item.allocationRatio ?? 0 : item.allocationAmount ?? 0).toFixed(2)),
  }));
}, { immediate: true });

function toCents(value: number) {
  return Math.round((value + Number.EPSILON) * 100);
}

function getAllocations(): CaseInvoiceApplyRequest['allocations'] | undefined {
  if (!draft.value.length || draft.value.some((item) =>
    !Number.isFinite(item.share) || Number(item.share) <= 0
    || Number(item.share) > (isRatio.value ? 100 : props.invoiceAmount))) {
    message.warning(isRatio.value ? '请填写大于 0 且不超过 100% 的分配比例' : '请填写大于 0 且不超过开票金额的分配金额');
    return undefined;
  }
  if (!balanced.value) {
    message.warning(isRatio.value ? '分配比例合计必须为 100%' : '分配金额合计必须等于开票金额');
    return undefined;
  }
  if (isRatio.value) {
    const amountCents = draft.value.map((item) =>
      Math.round(toCents(props.invoiceAmount) * Number(item.share) / 100));
    const balancingIndex = draft.value.reduce((largest, item, index) =>
      Number(item.share) > Number(draft.value[largest]?.share) ? index : largest, 0);
    amountCents[balancingIndex] = toCents(props.invoiceAmount)
      - amountCents.reduce((sum, amount, index) => index === balancingIndex ? sum : sum + amount, 0);
    if (amountCents.some((amount) => amount < 1)) {
      message.warning('每位分配人员的分配金额须至少为 0.01 元');
      return undefined;
    }
  }
  return draft.value.map((item) => ({
    subjectId: item.subjectId,
    ...(isRatio.value ? { ratio: item.share } : { amount: item.share }),
  }));
}

defineExpose({ getAllocations });
</script>

<template>
  <section class="allocation-adjustment">
    <h4>{{ isRatio ? '调整分配比例' : '调整分配金额' }}</h4>
    <Alert type="warning" show-icon message="分配已退回主办律师，调整后提交将重新发起分配确认。" />
    <Form layout="vertical">
      <FormItem
        v-for="(allocation, index) in allocations"
        :key="allocation.subjectId"
        :label="`${invoiceAllocationRoles[allocation.subjectType ?? ''] || '其他'}：${allocation.subjectName}`"
        required
      >
        <InputNumber
          v-if="draft[index]"
          v-model:value="draft[index].share"
          :min="0.01"
          :max="isRatio ? 100 : invoiceAmount"
          :precision="2"
          :controls="false"
          :disabled="disabled"
          :addon-after="isRatio ? '%' : '元'"
          class="full-width"
        />
      </FormItem>
    </Form>
    <div class="allocation-total" :class="{ 'allocation-total-invalid': !balanced }">
      <span>分配合计</span>
      <strong>{{ isRatio ? `${Number(total.toFixed(2))}%` : `¥ ${currency.format(total)}` }}</strong>
      <span v-if="!isRatio">开票金额 ¥ {{ currency.format(invoiceAmount) }}</span>
    </div>
  </section>
</template>

<style scoped>
.allocation-adjustment {
  display: grid;
  gap: 12px;
}
.allocation-adjustment h4 {
  margin: 0;
  color: hsl(var(--primary));
}
.full-width {
  width: 100%;
}
.allocation-total {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
}
.allocation-total-invalid {
  color: hsl(var(--destructive));
}
</style>
