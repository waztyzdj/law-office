<script setup lang="ts">
import type {
  CaseInvoiceContractOption,
  CaseInvoiceReceiptOption,
  CaseInvoiceSupplement,
} from '#/api/case/finance';

import { DatePicker, FormItem, Input, Select, message } from 'ant-design-vue';

const props = withDefaults(defineProps<{
  modelValue: CaseInvoiceSupplement;
  contracts?: CaseInvoiceContractOption[];
  receipts?: CaseInvoiceReceiptOption[];
  allowReceiptSelection?: boolean;
  disabled?: boolean;
  validateCourier?: boolean;
}>(), { contracts: () => [], receipts: () => [], allowReceiptSelection: true, disabled: false, validateCourier: true });
const emit = defineEmits<{ 'update:modelValue': [value: CaseInvoiceSupplement] }>();
const currency = new Intl.NumberFormat('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const getDatePopupContainer = (trigger: HTMLElement) => trigger.parentElement ?? trigger;

function updateField<K extends keyof CaseInvoiceSupplement>(key: K, value: CaseInvoiceSupplement[K]) {
  emit('update:modelValue', { ...props.modelValue, [key]: value });
}

function updatePaid(value?: boolean) {
  emit('update:modelValue', {
    ...props.modelValue,
    paid: value,
    receiptIds: value === true ? props.modelValue.receiptIds ?? [] : [],
  });
}

function receiptLabel(receipt: CaseInvoiceReceiptOption) {
  return [receipt.counterpartyName, `¥ ${currency.format(Number(receipt.amount))}`,
    receipt.occurredAt?.replace('T', ' ')].filter(Boolean).join(' · ');
}

function validate() {
  const email = props.modelValue.email?.trim();
  if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    message.warning('请输入有效邮箱');
    return false;
  }
  const data = props.modelValue;
  if (props.validateCourier && data.collectionMethod === 'courier'
    && (!data.recipientName?.trim() || !/^1\d{10}$/.test(data.recipientPhone?.trim() ?? '')
      || !data.province?.trim() || !data.city?.trim() || !data.district?.trim() || !data.detailAddress?.trim())) {
    message.warning('请完整填写收件人、手机号、省市区和详细地址');
    return false;
  }
  return true;
}

defineExpose({ validate });
</script>

<template>
  <FormItem label="是否已缴款">
    <Select :value="modelValue.paid == null ? undefined : modelValue.paid ? 'yes' : 'no'" allow-clear :disabled="disabled" placeholder="请选择"
      :options="[{ label: '是', value: 'yes' }, { label: '否', value: 'no' }]"
      @update:value="updatePaid($event == null ? undefined : $event === 'yes')" />
  </FormItem>
  <template v-if="modelValue.paid === true">
    <FormItem v-if="allowReceiptSelection" label="关联收费">
      <Select :value="modelValue.receiptIds" mode="multiple" allow-clear :disabled="disabled"
        :options="receipts.map((receipt) => ({ label: receiptLabel(receipt), value: receipt.id }))"
        :not-found-content="'暂无可关联收费'" placeholder="可多选本案未关联发票的收费"
        @update:value="updateField('receiptIds', Array.isArray($event) ? $event.map(String) : [])" />
    </FormItem>
    <FormItem label="付款人">
      <Input :value="modelValue.payer" :maxlength="100" :disabled="disabled" placeholder="请输入付款人姓名"
        @update:value="updateField('payer', $event)" />
    </FormItem>
    <FormItem label="付款时间">
      <DatePicker :value="modelValue.paidAt" format="YYYY-MM-DD" value-format="YYYY-MM-DD"
        :disabled="disabled" :get-popup-container="getDatePopupContainer"
        :popup-style="{ zIndex: 1300 }" placeholder="请选择付款时间" class="full-width"
        @update:value="updateField('paidAt', typeof $event === 'string' ? $event : undefined)" />
    </FormItem>
  </template>
  <FormItem label="邮箱">
    <Input :value="modelValue.email" :maxlength="100" :disabled="disabled" placeholder="请输入邮箱"
      @update:value="updateField('email', $event)" />
  </FormItem>
  <FormItem label="关联合同">
    <Select :value="modelValue.contractId" allow-clear :disabled="disabled"
      :options="contracts.map((contract) => ({ label: contract.name, value: contract.id }))"
      placeholder="请选择关联合同" @update:value="updateField('contractId', typeof $event === 'string' ? $event : undefined)" />
  </FormItem>
  <FormItem label="取件方式">
    <Select :value="modelValue.collectionMethod" allow-clear :disabled="disabled" placeholder="请选择取件方式"
      :options="[{ label: '自取', value: 'pickup' }, { label: '快递', value: 'courier' }]"
      @update:value="updateField('collectionMethod', $event === 'pickup' || $event === 'courier' ? $event : undefined)" />
  </FormItem>
  <FormItem v-if="modelValue.collectionMethod === 'pickup'" label="取件地点">
    <Input :value="modelValue.pickupLocation" :maxlength="200" :disabled="disabled" placeholder="请输入取件地点"
      @update:value="updateField('pickupLocation', $event)" />
  </FormItem>
  <template v-if="modelValue.collectionMethod === 'courier'">
    <slot name="courier">
      <FormItem label="收件人">
        <Input :value="modelValue.recipientName" :maxlength="100" :disabled="disabled"
          @update:value="updateField('recipientName', $event)" />
      </FormItem>
      <FormItem label="收件电话">
        <Input :value="modelValue.recipientPhone" :maxlength="45" :disabled="disabled"
          @update:value="updateField('recipientPhone', $event)" />
      </FormItem>
      <FormItem label="省/市/区">
        <div class="regions">
          <Input :value="modelValue.province" :maxlength="64" :disabled="disabled" placeholder="省份"
            @update:value="updateField('province', $event)" />
          <Input :value="modelValue.city" :maxlength="64" :disabled="disabled" placeholder="城市"
            @update:value="updateField('city', $event)" />
          <Input :value="modelValue.district" :maxlength="64" :disabled="disabled" placeholder="区县"
            @update:value="updateField('district', $event)" />
        </div>
      </FormItem>
      <FormItem label="详细地址">
        <Input :value="modelValue.detailAddress" :maxlength="255" :disabled="disabled"
          @update:value="updateField('detailAddress', $event)" />
      </FormItem>
      <FormItem label="邮政编码">
        <Input :value="modelValue.postalCode" :maxlength="20" :disabled="disabled"
          @update:value="updateField('postalCode', $event)" />
      </FormItem>
    </slot>
  </template>
</template>

<style scoped>
.full-width { width: 100%; }
.regions { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; }
@media (max-width: 600px) {
  .regions { grid-template-columns: 1fr; }
}
</style>
