<script setup lang="ts">
import type { CaseDetail, CaseIntakeDetail, MemberRole } from '#/api/case/management';

import { computed } from 'vue';
import { Alert, Button } from 'ant-design-vue';

import {
  caseStatus,
  caseTypes,
  criminalTypes,
  feeMethods,
  litigationStages,
  sortLitigationStages,
  sourceTypes,
} from '../constants';

const props = withDefaults(defineProps<{
  detail: CaseDetail;
  intake?: CaseIntakeDetail;
  intakeLoading?: boolean;
  intakeFailed?: boolean;
  showIntakeSummary?: boolean;
}>(), {
  intake: undefined,
  intakeLoading: false,
  intakeFailed: false,
});
const emit = defineEmits<{ showParties: []; retryIntake: [] }>();

/** 收案资料独立加载，失败时不把旧资料或默认值当作当前案件的业务事实。 */
function intakeValue(resolve: (intake: CaseIntakeDetail) => string | undefined) {
  if (props.intakeFailed) return '加载失败';
  if (props.intakeLoading) return '加载中…';
  return props.intake ? resolve(props.intake) || '' : '';
}
function yesNo(value?: boolean | null) {
  return value == null ? '' : value ? '是' : '否';
}
function memberNames(role: MemberRole) {
  return [...new Set(props.detail.members
    .filter((member) => member.relationType === role)
    .map((member) => member.userName || member.userId))].join('、');
}
function partyNames(role: string) {
  return [...new Set(props.detail.parties
    .filter((party) => party.relationType === role)
    .map((party) => party.partyName))].join('、');
}
const fields = computed(() => {
  const row = props.detail.record;
  const items = [
    { label: '案件流水号', value: row.caseSerialNo },
    { label: '案件编号', value: row.caseNo },
    { label: '所属分所', value: row.tenantName },
    { label: '案件类型', value: caseTypes[row.caseType] || row.caseType },
    { label: '案由', value: row.causeNameSnapshot },
    { label: '案件来源', value: sourceTypes[row.sourceType] },
    { label: '委托阶段', value: intakeValue((intake) => sortLitigationStages(intake.caseInfo?.litigationStages)
      .map((stage) => litigationStages[stage] || stage).join('、')) },
    { label: '是否法律援助', value: intakeValue((intake) => yesNo(intake.caseInfo?.legalAid)) },
    { label: '是否为涉外法律服务', value: intakeValue((intake) => yesNo(intake.caseInfo?.overseasLegalService)) },
    { label: '涉外国家/地区', value: intakeValue((intake) => intake.caseInfo?.overseasLegalService ? intake.caseInfo.overseasCountries : '') },
    { label: '刑事类型', value: row.criminalType ? criminalTypes[row.criminalType] || row.criminalType : undefined },
    { label: '案件状态', value: caseStatus[row.caseStatus] || row.caseStatus },
  ];
  if (row.projectName) items.push({ label: '项目名称', value: row.projectName });
  if (row.projectTypeNameSnapshot) items.push({ label: '项目类型', value: row.projectTypeNameSnapshot });
  if (row.sourceType === 'public') {
    items.push({ label: '提供部门', value: row.sourceDepartName });
    items.push({ label: '合作市场部门', value: row.marketDepartName });
  }
  return items;
});
const peopleFields = computed(() => [
  { label: '主办律师', value: memberNames('lead_lawyer') },
  { label: '协办律师', value: memberNames('co_lawyer') },
  { label: '律助', value: memberNames('legal_assistant') },
  ...(props.detail.record.caseType === 'criminal'
    ? [{ label: '犯罪嫌疑人', value: partyNames('criminal_suspect') }] : []),
  { label: '委托人', value: partyNames('entrusting') },
  { label: '利益相对方', value: partyNames('relative_opponent') },
  { label: '利害关系人', value: partyNames('interested_party') },
  ...(props.detail.record.sourceType === 'public'
    ? [{ label: '案源提供人', value: memberNames('source_provider') }] : []),
]);
const court = computed(() => intakeValue((intake) => intake.caseInfo?.courtName));
const description = computed(() => intakeValue((intake) => intake.caseInfo?.caseDescription));
const currency = new Intl.NumberFormat('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const intakeFields = computed(() => {
  const client = props.intake?.clientInfo;
  const fee = props.intake?.feeInfo;
  return [
    { label: '客户名称', value: client?.clientName },
    { label: '联系电话', value: client?.phone },
    { label: '邮箱地址', value: client?.email },
    { label: '地址', value: client?.address },
    { label: '收费方式', value: fee?.feeMethod && (feeMethods[fee.feeMethod] || fee.feeMethod) },
    { label: '标的金额（元）', value: fee?.targetAmount == null ? '' : currency.format(fee.targetAmount) },
    { label: '累计应收金额（元）', value: fee?.cumulativeReceivable == null ? '' : currency.format(fee.cumulativeReceivable) },
    { label: '收费补充说明', value: fee?.supplement },
  ];
});
const receivedAt = computed(() => {
  if (props.intakeFailed) return props.detail.record.receiveDate || '加载失败';
  if (props.intakeLoading) return props.detail.record.receiveDate || '加载中…';
  return props.intake?.receivedAt || props.detail.record.receiveDate || '';
});
</script>

<template>
  <div class="overview">
    <dl class="facts basic-facts">
      <div v-for="field in fields" :key="field.label" class="fact">
        <dt>{{ field.label }}：</dt>
        <dd>{{ field.value }}</dd>
      </div>
    </dl>

    <dl class="facts people-summary" aria-label="案件人员及当事人摘要">
      <div v-for="field in peopleFields" :key="field.label" class="fact">
        <dt>{{ field.label }}：</dt>
        <dd>{{ field.value }}</dd>
      </div>
    </dl>

    <div class="parties-link">
      <Button type="link" :disabled="!detail.parties.length" @click="emit('showParties')">查看全部当事人</Button>
    </div>

    <dl class="facts case-description">
      <div class="fact">
        <dt>审理法院：</dt><dd>{{ court }}</dd>
      </div>
      <div class="fact">
        <dt>案件陈述：</dt><dd>{{ description }}</dd>
      </div>
      <div v-if="detail.record.remark" class="fact">
        <dt>案件备注：</dt><dd>{{ detail.record.remark }}</dd>
      </div>
    </dl>

    <section v-if="showIntakeSummary" class="intake-summary">
      <h3>收案客户及收费信息</h3>
      <Alert v-if="intakeFailed" type="error" message="收案信息加载失败" show-icon>
        <template #action><Button type="primary" ghost @click="emit('retryIntake')">重试</Button></template>
      </Alert>
      <div v-else-if="intakeLoading">正在加载收案信息…</div>
      <dl v-else class="facts intake-facts">
        <div v-for="field in intakeFields" :key="field.label" class="fact">
          <dt>{{ field.label }}：</dt><dd>{{ field.value }}</dd>
        </div>
      </dl>
    </section>
    <dl class="facts record-meta">
      <dt>录入人：</dt><dd>{{ detail.record.creatorName || detail.record.createBy }}</dd>
      <dt>收案时间：</dt><dd>{{ receivedAt }}</dd>
    </dl>
  </div>
</template>

<style scoped>
.overview { min-width: 0; }
.facts {
  display: grid;
  gap: 18px 24px;
  margin: 0;
  min-width: 0;
  overflow-wrap: anywhere;
}
.basic-facts,
.people-summary {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}
.basic-facts {
  padding-block: 4px 24px;
}
.fact {
  display: flex;
  align-items: baseline;
  min-width: 0;
}
.facts dt {
  color: hsl(var(--muted-foreground));
  font-size: 13px;
  flex-shrink: 0;
}
.facts dd {
  min-width: 0;
  margin: 0;
}
.people-summary {
  padding-block: 24px 16px;
  border-top: 1px dashed hsl(var(--border));
}
.parties-link {
  display: flex;
  justify-content: center;
  margin-bottom: 16px;
  border-bottom: 1px dashed hsl(var(--border));
}
.case-description {
  gap: 16px;
}
.case-description dd {
  white-space: pre-line;
}
.intake-summary {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px dashed hsl(var(--border));
}
.intake-summary h3 { margin: 0 0 14px; color: hsl(var(--primary)); font-size: 14px; font-weight: 600; }
.intake-facts { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.intake-facts dd { white-space: pre-line; }
.record-meta {
  grid-template-columns: max-content minmax(0, max-content);
  justify-content: end;
  column-gap: 0;
  align-items: baseline;
  padding-top: 24px;
  font-variant-numeric: tabular-nums;
}
.record-meta dt { text-align: right; }
@media (max-width: 1100px) {
  .basic-facts,
  .people-summary { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 640px) {
  .basic-facts,
  .intake-facts,
  .people-summary { grid-template-columns: 1fr; }
  .fact { flex-wrap: wrap; gap: 4px 0; }
  .record-meta { justify-content: start; }
}
</style>
