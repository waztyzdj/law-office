<script setup lang="ts">
import type { CaseAdvancedFilters, CaseQuery, IntakeFeeMethod } from '#/api/case/management';
import type { UserPickerValue } from '#/components/user-picker';

import { ref, watch } from 'vue';
import { Button, CheckboxGroup, DatePicker, Form, FormItem, Input, Select, message } from 'ant-design-vue';

import { UserPicker } from '#/components/user-picker';
import { caseStatusFilter, feeMethods, options, sourceTypes } from '../constants';

const props = defineProps<{ query: CaseQuery; open: boolean; loading: boolean }>();
const emit = defineEmits<{ apply: [filters: Partial<CaseQuery>] }>();
const draft = ref<CaseAdvancedFilters>({});
const textFields = [
  { key: 'caseSerialNo', label: '案件流水号', maxLength: 200 },
  { key: 'caseTitle', label: '案件名称', maxLength: 200 },
  { key: 'caseNo', label: '案件编号', maxLength: 200 },
  { key: 'entrustingName', label: '委托人', maxLength: 200 },
  { key: 'opponentName', label: '利益相对方', maxLength: 200 },
  { key: 'interestedPartyName', label: '利害关系人', maxLength: 200 },
  { key: 'criminalSuspectName', label: '犯罪嫌疑人', maxLength: 200 },
  { key: 'overseasCountries', label: '涉外国家/地区', maxLength: 500 },
] as const;
const memberFields = [
  { key: 'leadLawyerIds', label: '主办律师' },
  { key: 'coLawyerIds', label: '协办律师' },
  { key: 'legalAssistantIds', label: '律师助理' },
] as const;
const dateFields = [
  { from: 'receivedFrom', to: 'receivedTo', label: '收案时间' },
  { from: 'reviewedFrom', to: 'reviewedTo', label: '成案审核时间' },
  { from: 'closureAppliedFrom', to: 'closureAppliedTo', label: '申请结案时间' },
  { from: 'closureApprovedFrom', to: 'closureApprovedTo', label: '结案通过时间' },
  { from: 'contractEffectiveFrom', to: 'contractEffectiveTo', label: '合同生效时间' },
] as const;
const contractEffectiveField = dateFields[4];
type MemberKey = typeof memberFields[number]['key'];
type DateField = typeof dateFields[number];
const filterKeys = [
  'sourceTypes', 'caseStatuses', 'currentStage', ...textFields.map((field) => field.key),
  ...memberFields.map((field) => field.key), ...dateFields.flatMap((field) => [field.from, field.to]),
  'feeMethod', 'legalAid',
] satisfies Array<keyof CaseAdvancedFilters>;
const allValue = '__all__';
const yesNoOptions = [{ value: allValue, label: '全部' }, { value: 'true', label: '是' }, { value: 'false', label: '否' }];
const feeMethodOptions = [{ value: allValue, label: '全部' }, ...options(feeMethods)];
function booleanValue(value: unknown) { return value === 'true' ? true : value === 'false' ? false : undefined; }
function booleanSelection(value: boolean | undefined) { return value == null ? allValue : String(value); }
function updateFeeMethod(value: unknown) { draft.value.feeMethod = typeof value === 'string' && value in feeMethods ? value as IntakeFeeMethod : undefined; }

function copyApplied() {
  draft.value = Object.fromEntries(filterKeys.map((key) => {
    const value = props.query[key];
    return [key, Array.isArray(value) ? [...value] : value];
  })) as CaseAdvancedFilters;
}
watch(() => props.open, (open) => { if (open) copyApplied(); }, { immediate: true });
// 顶部快捷状态是同一已应用条件；只同步状态，排序/分页不能覆盖其他未确认草稿。
watch(() => props.query.caseStatuses, (values) => {
  if (props.open) draft.value.caseStatuses = values ? [...values] : undefined;
}, { deep: true });
// 阶段快捷筛选没有在高级筛选中单独展示，仍同步并应用当前值；点击重置则明确清除。
watch(() => props.query.currentStage, (value) => {
  if (props.open) draft.value.currentStage = value;
});

function updateMember(key: MemberKey, value: UserPickerValue) {
  draft.value[key] = typeof value === 'string' && value ? [value] : undefined;
}
function range(field: DateField): [string, string] | undefined {
  const from = draft.value[field.from], to = draft.value[field.to];
  return from && to ? [from, to] : undefined;
}
function updateRange(field: DateField, value: unknown) {
  const dates = Array.isArray(value) ? value : [];
  draft.value[field.from] = typeof dates[0] === 'string' ? dates[0] : undefined;
  draft.value[field.to] = typeof dates[1] === 'string' ? dates[1] : undefined;
}
function handleApply() {
  if (props.loading) return;
  const next = Object.fromEntries(filterKeys.map((key) => {
    const value = draft.value[key];
    return [key, typeof value === 'string' ? value.trim() || undefined
      : Array.isArray(value) ? (value.length ? [...value] : undefined) : value];
  })) as CaseAdvancedFilters;
  if (dateFields.some((field) => next[field.from] && next[field.to] && next[field.from]! > next[field.to]!)) {
    message.warning('开始日期不能晚于结束日期');
    return;
  }
  emit('apply', next);
}
function handleReset() {
  draft.value = {};
  emit('apply', {
    ...Object.fromEntries(filterKeys.map((key) => [key, undefined])),
    keyword: undefined, caseStatus: undefined, sourceType: undefined,
  });
}
</script>

<template>
  <section v-if="open" class="advanced-filter" aria-label="案件高级筛选">
    <Form layout="horizontal" class="filter-grid" @submit.prevent="handleApply">
      <FormItem label="案件来源" class="filter-full-row">
        <CheckboxGroup v-model:value="draft.sourceTypes" :options="options(sourceTypes)" />
      </FormItem>
      <FormItem label="案件状态" class="filter-full-row">
        <CheckboxGroup v-model:value="draft.caseStatuses" :options="options(caseStatusFilter)" />
      </FormItem>
      <FormItem v-for="field in textFields.slice(0, 2)" :key="field.key" :label="field.label">
        <Input v-model:value="draft[field.key]" allow-clear :maxlength="field.maxLength" :placeholder="`${field.label}（模糊搜索）`"
          @press-enter.prevent="handleApply" />
      </FormItem>
      <FormItem :label="contractEffectiveField.label">
        <DatePicker.RangePicker
          :value="range(contractEffectiveField)" value-format="YYYY-MM-DD" class="w-full"
          :placeholder="['开始日期', '结束日期']"
          @update:value="(value) => updateRange(contractEffectiveField, value)"
        />
      </FormItem>
      <FormItem v-for="field in textFields.slice(2)" :key="field.key" :label="field.label">
        <Input v-model:value="draft[field.key]" allow-clear :maxlength="field.maxLength" :placeholder="`${field.label}（模糊搜索）`"
          @press-enter.prevent="handleApply" />
      </FormItem>
      <FormItem v-for="field in memberFields" :key="field.key" :label="field.label">
        <UserPicker mode="single" :value="draft[field.key]?.[0]" :placeholder="`选择${field.label}`"
          @update:value="(value) => updateMember(field.key, value)" />
      </FormItem>
      <FormItem v-for="field in dateFields.filter((item) => item.from !== contractEffectiveField.from)" :key="field.from" :label="field.label">
        <DatePicker.RangePicker :value="range(field)" value-format="YYYY-MM-DD" class="w-full" :placeholder="['开始日期', '结束日期']"
          @update:value="(value) => updateRange(field, value)" />
      </FormItem>
      <FormItem label="收费方式">
        <Select :value="draft.feeMethod ?? allValue" allow-clear :options="feeMethodOptions" @update:value="updateFeeMethod" />
      </FormItem>
      <FormItem label="是否法律援助">
        <Select :value="booleanSelection(draft.legalAid)" allow-clear :options="yesNoOptions" placeholder="全部"
          @update:value="(value) => draft.legalAid = booleanValue(value)" />
      </FormItem>
      <div class="filter-actions">
        <Button :disabled="loading" @click="handleReset">重置</Button>
        <Button type="primary" html-type="button" :loading="loading" @click="handleApply">确认筛选</Button>
      </div>
    </Form>
  </section>
</template>

<style scoped>
.advanced-filter { padding: 18px 20px; border-bottom: 1px solid hsl(var(--border)); }
.filter-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 0 16px; }
.filter-grid :deep(.ant-form-item) { min-width: 0; margin-bottom: 18px; }
.filter-grid :deep(.ant-form-item-row) { flex-wrap: nowrap; align-items: center; }
.filter-grid :deep(.ant-form-item-label) { flex: 0 0 auto; width: auto; max-width: none; padding: 0 8px 0 0; white-space: nowrap; }
.filter-grid :deep(.ant-form-item-control) { flex: 1 1 0; min-width: 0; }
.filter-grid :deep(.ant-form-item-control-input-content) { min-width: 0; }
.filter-grid :deep(.ant-select) { width: 100%; }
.filter-grid :deep(.ant-picker) { min-width: 0; }
.filter-full-row { grid-column: 1 / -1; }
.filter-full-row :deep(.ant-checkbox-group) { display: flex; flex-wrap: wrap; gap: 10px 20px; }
.filter-full-row :deep(.ant-checkbox-wrapper) { margin-inline-start: 0; }
.filter-actions { display: flex; grid-column: 1 / -1; justify-content: flex-end; gap: 8px; }
@media (max-width: 1200px) { .filter-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
@media (max-width: 900px) { .filter-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 600px) { .advanced-filter { padding: 14px 12px; } .filter-grid { grid-template-columns: 1fr; } }
</style>
