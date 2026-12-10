<script setup lang="ts">
import type { CaseDetail, CaseIntakeDetail, CaseLifecycleDetail, MemberRole, Party } from '#/api/case/management';

import { computed } from 'vue';

import {
  caseStatus,
  caseTypes,
  feeMethods,
  litigationStages,
  sortLitigationStages,
  sourceTypes,
} from '../constants';

interface FinanceSummary {
  feeMethod?: string | null;
  cumulativeReceivable?: number | null;
  cumulativeReceived?: number | null;
  supplement?: string | null;
}
const props = defineProps<{
  detail: CaseDetail;
  intake?: CaseIntakeDetail;
  lifecycle?: CaseLifecycleDetail;
  finance?: { summary?: FinanceSummary | null };
}>();
const row = computed(() => props.detail.record);
const summary = computed(() => props.finance?.summary);
const memberNames = (role: MemberRole) => [...new Set(props.detail.members
  .filter((member) => member.relationType === role)
  .map((member) => member.userName || member.userId))].join('、');

/** 打印沿用服务端已脱敏的证件字段，不从可编辑原始证件字段回退取值。 */
function partyLabel(party: Party) {
  const identity = party.maskedIdNo || party.maskedCreditCode;
  if (!identity) return party.partyName;
  const label = party.maskedIdNo ? (party.idType === 'id_card' ? '身份证' : '证件') : '统一社会信用代码';
  return `${party.partyName}（${label}：${identity}）`;
}
const partyNames = (role: string) => [...new Set(props.detail.parties
  .filter((party) => party.relationType === role).map(partyLabel))].join('、');
const yesNo = (value?: boolean | null) => value == null ? '' : value ? '是' : '否';
function amount(value?: number | null) {
  return value == null || !Number.isFinite(Number(value)) ? '' : Number(value).toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
}
const caseRows = computed(() => [
  [{ label: '案件类型', value: caseTypes[row.value.caseType] }],
  [{ label: '案件名称', value: row.value.caseTitle }],
  [
    { label: '案由', value: row.value.causeNameSnapshot || row.value.projectTypeNameSnapshot },
    { label: '委托阶段', value: sortLitigationStages(props.intake?.caseInfo?.litigationStages)
      .map((stage) => litigationStages[stage] || stage).join('、') },
  ],
  [{ label: '委托人', value: partyNames('entrusting') }],
  [
    { label: '收案时间', value: props.intake?.receivedAt || row.value.receiveDate },
    { label: '所属分所', value: row.value.tenantName },
  ],
  [
    { label: '案件流水号', value: row.value.caseSerialNo },
    { label: '案件编号', value: row.value.caseNo },
  ],
  [
    { label: '案件状态', value: caseStatus[props.lifecycle?.caseStatus || row.value.caseStatus] },
    { label: '案件来源', value: sourceTypes[row.value.sourceType] },
  ],
  [{ label: '主办律师', value: memberNames('lead_lawyer') }],
  [{ label: '协办律师', value: memberNames('co_lawyer') }],
  [{ label: '律助', value: memberNames('legal_assistant') }],
  [{ label: '录入人', value: row.value.creatorName || row.value.createBy }],
  [{ label: '是否法律援助', value: yesNo(props.intake?.caseInfo?.legalAid) }],
  [{ label: '案件陈述', value: props.intake?.caseInfo?.caseDescription }],
  [{ label: '是否为涉外法律服务', value: yesNo(props.intake?.caseInfo?.overseasLegalService) }],
  [{ label: '涉外国家/地区', value: props.intake?.caseInfo?.overseasLegalService ? props.intake.caseInfo.overseasCountries : '' }],
  ...(row.value.caseType === 'criminal' ? [[{ label: '犯罪嫌疑人', value: partyNames('criminal_suspect') }]] : []),
]);
const financeRows = computed(() => {
  const method = summary.value?.feeMethod ?? props.intake?.feeInfo?.feeMethod;
  return [
    [
      { label: '收费方式', value: method ? feeMethods[method] || method : '' },
      { label: '累计应收金额（元）', value: amount(summary.value?.cumulativeReceivable ?? props.intake?.feeInfo?.cumulativeReceivable) },
    ],
    [{ label: '累计已收金额（元）', value: amount(summary.value?.cumulativeReceived) }],
    [{ label: '收费补充说明', value: summary.value?.supplement ?? props.intake?.feeInfo?.supplement }],
  ];
});

// Code 39 九元素编码：1 为宽条/空、0 为窄条/空，宽窄比 2:1；前后各保留十个窄模块静区。
// 标准字符映射参考 ZXing Code39Reader 的 CHARACTER_ENCODINGS，星号仅用于起止符。
const code39Alphabet = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%';
const code39Patterns = [
  0x034, 0x121, 0x061, 0x160, 0x031, 0x130, 0x070, 0x025, 0x124, 0x064,
  0x109, 0x049, 0x148, 0x019, 0x118, 0x058, 0x00d, 0x10c, 0x04c, 0x01c,
  0x103, 0x043, 0x142, 0x013, 0x112, 0x052, 0x007, 0x106, 0x046, 0x016,
  0x181, 0x0c1, 0x1c0, 0x091, 0x190, 0x0d0, 0x085, 0x184, 0x0c4, 0x0a8,
  0x0a2, 0x08a, 0x02a,
];
const barcode = computed(() => {
  const value = row.value.caseSerialNo;
  // 字符集不支持时保留真实流水号文字，不生成内容被修改的条码。
  if (!value || [...value].some((char) => !code39Alphabet.includes(char))) return undefined;
  const patterns = [0x094, ...[...value].map((char) => code39Patterns[code39Alphabet.indexOf(char)]!), 0x094];
  const bars: Array<{ x: number; width: number }> = [];
  let offset = 10;
  for (const pattern of patterns) {
    for (let i = 0; i < 9; i++) {
      const width = ((pattern >> (8 - i)) & 1) === 1 ? 2 : 1;
      if (i % 2 === 0) bars.push({ x: offset, width });
      offset += width;
    }
    offset++;
  }
  return { bars, width: offset + 9 };
});
</script>

<template>
  <article class="case-print-sheet">
    <h1>案件导出</h1>
    <section v-for="section in [{ title: '案件详情', rows: caseRows }, { title: '财务信息', rows: financeRows }]" :key="section.title">
      <h2>{{ section.title }}</h2>
      <table :aria-label="section.title">
        <colgroup><col class="label-col" /><col /><col class="label-col" /><col /></colgroup>
        <tbody>
          <tr v-for="fields in section.rows" :key="fields[0]?.label">
            <template v-for="field in fields" :key="field.label">
              <th scope="row">{{ field.label }}</th>
              <td :colspan="fields.length === 1 ? 3 : 1">{{ field.value }}</td>
            </template>
          </tr>
        </tbody>
      </table>
    </section>
    <figure class="serial-barcode" aria-label="案件流水号条码">
      <svg v-if="barcode" :viewBox="`0 0 ${barcode.width} 60`" :width="barcode.width" height="60" role="img" :aria-label="`案件流水号 ${row.caseSerialNo}`" xmlns="http://www.w3.org/2000/svg">
        <rect width="100%" height="60" fill="white" />
        <rect v-for="bar in barcode.bars" :key="bar.x" :x="bar.x" y="0" :width="bar.width" height="60" fill="black" />
      </svg>
      <figcaption>{{ row.caseSerialNo }}</figcaption>
    </figure>
  </article>
</template>

<style scoped>
.case-print-sheet { color: #222; background: #fff; padding: 20px; font-family: 'Microsoft YaHei', 'PingFang SC', sans-serif; font-size: 14px; line-height: 1.6; }
h1 { margin: 0 0 20px; font-size: 20px; font-weight: 600; }
h2 { margin: 20px 0 10px; font-size: 16px; font-weight: 500; break-after: avoid; }
table { width: 100%; border-collapse: collapse; table-layout: fixed; }
.label-col { width: 18%; }
th, td { border: 1px solid #b8b8b8; padding: 8px 10px; vertical-align: top; text-align: left; overflow-wrap: anywhere; white-space: pre-wrap; }
th { font-weight: 400; color: #1558a6; background: #f7f7f7; }
td { min-height: 38px; }
tr { break-inside: avoid; }
.serial-barcode { display: flex; flex-direction: column; align-items: center; gap: 4px; margin: 28px 0 0; break-inside: avoid; }
.serial-barcode svg { max-width: 100%; }
figcaption { overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
@media print {
  .case-print-sheet { padding: 0; font-size: 10pt; }
  h1 { margin-bottom: 12px; font-size: 15pt; }
  h2 { margin-top: 14px; font-size: 12pt; }
  th, td { padding: 6px 8px; }
}
</style>
