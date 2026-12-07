<script setup lang="ts">
import type { CaseRecord, CaseStageCode, CaseStageStatus } from '#/api/case/management';

import { computed } from 'vue';
import { CheckOutlined, CloseOutlined, ClockCircleOutlined } from '@ant-design/icons-vue';
import { Badge, Tag, Tooltip } from 'ant-design-vue';

import { caseStatus, caseTypes, sourceTypes, statusColors, typeColors } from '../constants';

const props = defineProps<{ record: CaseRecord }>();
const emit = defineEmits<{ open: [record: CaseRecord] }>();
const stages: Array<{ code: CaseStageCode; title: string }> = [
  { code: 'intake', title: '成案审核' }, { code: 'contract', title: '合同审核' },
  { code: 'closing', title: '结案审核' }, { code: 'archive', title: '卷宗归档' },
];
const stageLabels: Record<CaseStageStatus, string> = {
  not_started: '未开始', draft: '待提交', pending: '审核中', approved: '已完成',
  rejected: '已退回', withdrawn: '已撤回', canceled: '已取消',
};
const progress = computed(() => stages.map((stage) => ({
  ...stage, status: props.record.stages?.find((value) => value.stageCode === stage.code)?.stageStatus ?? 'not_started',
})));
const fields = computed(() => [
  { label: '案件流水号', value: props.record.caseSerialNo },
  { label: '案件编号', value: props.record.caseNo },
  { label: '案件来源', value: sourceTypes[props.record.sourceType] },
  { label: '案件类型', value: caseTypes[props.record.caseType] },
  { label: '主办律师', value: props.record.leadLawyerName },
  { label: '收案时间', value: props.record.receivedAt?.replace('T', ' ') },
  { label: '所属分所', value: props.record.tenantName },
  { label: '委托人', value: props.record.entrustingNames },
  ...(props.record.opponentNames ? [{ label: '利益相对方', value: props.record.opponentNames }] : []),
  ...(props.record.criminalSuspectNames ? [{ label: '犯罪嫌疑人', value: props.record.criminalSuspectNames }] : []),
  ...(props.record.interestedPartyNames ? [{ label: '利害关系人', value: props.record.interestedPartyNames }] : []),
]);
</script>

<template>
  <article class="case-row">
    <div class="case-heading">
      <div class="case-title-group">
        <Tag :color="typeColors[record.caseType]">{{ caseTypes[record.caseType].replace(/案件$/, '') }}</Tag>
        <button class="case-title" @click="emit('open', record)">{{ record.caseTitle }}</button>
        <Badge class="case-status" :status="statusColors[record.caseStatus]" :text="caseStatus[record.caseStatus]" />
      </div>
      <div class="case-progress">
        <ol class="stage-list" aria-label="案件办理阶段">
          <li v-for="stage in progress" :key="stage.code" :class="['stage', `stage-${stage.status}`]">
            <Tooltip :title="`${stage.title}：${stageLabels[stage.status]}`">
              <span class="stage-content" :aria-label="`${stage.title}：${stageLabels[stage.status]}`">
                <span class="stage-dot">
                  <CheckOutlined v-if="stage.status === 'approved'" />
                  <CloseOutlined v-else-if="stage.status === 'rejected'" />
                  <ClockCircleOutlined v-else-if="stage.status === 'pending'" />
                </span>
                {{ stage.title }}
              </span>
            </Tooltip>
          </li>
        </ol>
      </div>
    </div>
    <dl class="case-facts">
      <div v-for="field in fields" :key="field.label" class="case-fact">
        <dt>{{ field.label }}：</dt><dd>{{ field.value }}</dd>
      </div>
    </dl>
    <div class="case-description"><span>案件陈述：</span><p>{{ record.caseDescription }}</p></div>
  </article>
</template>

<style scoped>
.case-row { padding: 22px 0; border-bottom: 1px solid hsl(var(--border)); }
.case-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 20px; }
.case-title-group { display: flex; flex: 1; align-items: flex-start; gap: 8px; min-width: 0; }
.case-title-group :deep(.ant-tag) { flex: none; margin: 2px 0 0; }
.case-title { min-width: 0; padding: 0; border: 0; background: none; color: hsl(var(--foreground)); font-size: 16px; font-weight: 600; text-align: left; line-height: 1.6; overflow-wrap: anywhere; cursor: pointer; }
.case-title:hover { color: hsl(var(--primary)); }
.case-title-group { flex-wrap: wrap; }
.case-title-group .case-title { flex: 0 1 auto; }
.case-title-group :deep(.case-status) { flex: none; margin-top: 3px; white-space: nowrap; }
.case-title-group :deep(.case-status .ant-badge-status-dot) { display: none; }
.case-progress { display: flex; flex: none; flex-direction: column; align-items: flex-end; }
.stage-list { display: flex; flex-wrap: wrap; gap: 7px 14px; margin: 0; padding: 0; list-style: none; }
.stage { color: hsl(var(--muted-foreground)); font-size: 12px; }
.stage-content { display: flex; align-items: center; gap: 5px; }
.stage-dot { display: inline-grid; width: 15px; height: 15px; place-items: center; border: 1px solid currentColor; border-radius: 50%; font-size: 9px; }
.stage-approved { color: #389e0d; }
.stage-pending { color: hsl(var(--primary)); }
.stage-rejected { color: #cf1322; }
.case-facts { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 9px 22px; margin: 18px 0 0; font-size: 13px; line-height: 1.7; }
.case-fact { display: flex; min-width: 0; align-items: baseline; }
.case-fact dt, .case-description > span { flex: none; color: hsl(var(--muted-foreground)); }
.case-fact dd { min-width: 0; margin: 0; overflow-wrap: anywhere; }
.case-description { display: flex; gap: 0; margin-top: 10px; font-size: 13px; line-height: 1.8; }
.case-description p { display: -webkit-box; margin: 0; overflow: hidden; overflow-wrap: anywhere; -webkit-line-clamp: 2; -webkit-box-orient: vertical; white-space: pre-line; }
@media (max-width: 1200px) { .case-facts { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
@media (max-width: 960px) { .case-heading { flex-direction: column; gap: 12px; } .case-progress { align-items: flex-start; } .case-facts { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 600px) { .case-facts { grid-template-columns: 1fr; gap: 7px; } .stage-list { gap: 7px 10px; } .stage { font-size: 11px; } }
</style>
