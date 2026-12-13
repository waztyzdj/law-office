<script setup lang="ts">
import type {
  CaseLifecycleAction,
  CaseLifecycleDetail,
  CaseRecord,
} from '#/api/case/management';
import { computed } from 'vue';
import {
  CheckCircleOutlined,
  CloudDownloadOutlined,
  EditOutlined,
  FileAddOutlined,
  FileDoneOutlined,
  FileTextOutlined,
  FolderOpenOutlined,
  FormOutlined,
  InboxOutlined,
  PayCircleOutlined,
  RollbackOutlined,
  SendOutlined,
} from '@ant-design/icons-vue';
import { Badge, Button, Divider, Steps, Tag } from 'ant-design-vue';
import { caseStatus, caseTypes, statusColors, typeColors } from '../constants';

const props = defineProps<{
  record: CaseRecord;
  lifecycle?: CaseLifecycleDetail;
  loading: boolean;
  busy: boolean;
}>();
const emit = defineEmits<{ action: [action: CaseLifecycleAction] }>();
const businessActionOrder = [
  'contract_apply', 'letter_apply', 'invoice_apply', 'receipt_record', 'case_export', 'closure_submit',
];
const orderedActions = computed(() => [...(props.lifecycle?.actions ?? [])].sort((left, right) =>
  businessActionOrder.indexOf(left.actionCode) - businessActionOrder.indexOf(right.actionCode),
));

const stages = [
  { code: 'intake', title: '成案审核' },
  { code: 'contract', title: '合同审核' },
  { code: 'closing', title: '结案审核' },
  { code: 'archive', title: '卷宗归档' },
] as const;
const stageIndex = computed(() =>
  Math.max(0, stages.findIndex((stage) => stage.code === props.lifecycle?.currentStage)),
);
const stepItems = computed(() =>
  stages.map((stage, index) => {
    const value = props.lifecycle?.stages.find((item) => item.stageCode === stage.code);
    const status = value?.stageStatus;
    return {
      title: stage.title,
      status: stepStatus(status, index),
      description: statusLabel(status),
    };
  }),
);
const iconMap: Record<string, unknown> = {
  edit_draft: EditOutlined,
  intake_collect: InboxOutlined,
  intake_submit: SendOutlined,
  intake_withdraw: RollbackOutlined,
  contract_apply: FileAddOutlined,
  contract_submit: SendOutlined,
  contract_withdraw: RollbackOutlined,
  letter_apply: FormOutlined,
  closure_apply: FileDoneOutlined,
  invoice_apply: FileTextOutlined,
  receipt_record: PayCircleOutlined,
  closure_submit: SendOutlined,
  closure_withdraw: RollbackOutlined,
  archive_submit: FolderOpenOutlined,
  case_export: CloudDownloadOutlined,
};
function statusLabel(status?: string) {
  return {
    not_started: '未开始',
    draft: '待提交',
    pending: '审核中',
    approved: '已完成',
    rejected: '已退回',
    withdrawn: '已撤回',
    canceled: '已取消',
  }[status || 'not_started'];
}
function stepStatus(status: string | undefined, index: number): 'wait' | 'process' | 'finish' | 'error' {
  if (status === 'rejected') return 'error';
  if (index < stageIndex.value || status === 'approved') return 'finish';
  if (index === stageIndex.value) return 'process';
  return 'wait';
}
function actionIcon(actionCode: string) {
  return iconMap[actionCode] || CheckCircleOutlined;
}
</script>

<template>
  <section class="lifecycle-header" aria-label="案件阶段工作台">
    <div class="header-main">
      <div class="case-heading">
        <span class="case-icon" aria-hidden="true"><FileTextOutlined /></span>
        <div class="min-w-0">
          <h1 class="case-title">{{ record.caseTitle }}</h1>
          <div class="case-meta">
            <Tag :color="typeColors[record.caseType]">{{ caseTypes[record.caseType] }}</Tag>
            <Badge :status="statusColors[record.caseStatus]" :text="caseStatus[record.caseStatus]" />
            <span class="case-number">案件流水号 {{ record.caseSerialNo }}</span>
            <span class="case-number">案件编号 {{ record.caseNo }}</span>
          </div>
        </div>
      </div>
      <div class="header-actions" aria-label="案件操作">
        <template v-for="action in orderedActions" :key="action.actionCode">
          <Button
            type="primary"
            :ghost="businessActionOrder.includes(action.actionCode) && action.actionCode !== 'closure_submit'"
            :disabled="busy || !action.enabled"
            :loading="busy && action.actionCode === 'case_export'"
            @click="emit('action', action)"
          >
            <template #icon><component :is="actionIcon(action.actionCode)" /></template>
            {{ action.title }}
          </Button>
          <slot v-if="action.actionCode === 'invoice_apply'" name="after-invoice-apply" />
        </template>
        <slot name="actions" />
        <slot
          v-if="!orderedActions.some((action) => action.actionCode === 'invoice_apply')"
          name="after-invoice-apply"
        />
      </div>
    </div>
    <Divider class="header-divider" />
    <div class="stage-row">
      <Steps
        :current="stageIndex"
        :items="stepItems"
        :responsive="false"
        class="case-steps"
      />
      <Tag v-if="loading" color="processing">状态加载中</Tag>
    </div>
  </section>
</template>

<style scoped>
.lifecycle-header {
  flex-shrink: 0;
  padding: 20px 22px 16px;
  border: 1px solid hsl(var(--border));
  border-radius: 8px;
  background: hsl(var(--background));
}
.header-main,
.stage-row,
.case-heading,
.case-meta {
  display: flex;
  align-items: center;
}
.header-main {
  justify-content: space-between;
  align-items: flex-start;
  gap: 20px;
}
.case-heading {
  min-width: 0;
  align-items: flex-start;
  gap: 12px;
}
.case-icon {
  display: grid;
  flex: none;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 8px;
  background: hsl(var(--primary) / 10%);
  color: hsl(var(--primary));
  font-size: 20px;
}
.case-title {
  margin: 0;
  font-size: 18px;
  font-weight: 650;
  line-height: 1.4;
  overflow-wrap: anywhere;
}
.case-meta {
  flex-wrap: wrap;
  gap: 6px 12px;
  margin-top: 6px;
}
.case-meta :deep(.ant-tag) {
  margin-inline-end: 0;
}
.case-number {
  color: hsl(var(--muted-foreground));
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}
.header-actions {
  display: flex;
  flex: none;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
  max-width: 58%;
}
.header-divider {
  margin: 16px 0;
}
.stage-row {
  gap: 16px;
}
.case-steps {
  flex: 1;
  min-width: 0;
}
.case-steps :deep(.ant-steps-item-title) {
  font-weight: 600;
}
@media (max-width: 900px) {
  .header-main {
    flex-direction: column;
  }
  .header-actions {
    justify-content: flex-start;
    max-width: none;
  }
}
@media (max-width: 640px) {
  .lifecycle-header {
    padding: 16px;
  }
  .stage-row {
    align-items: flex-start;
  }
  .case-steps :deep(.ant-steps-item) {
    flex: 1;
    padding-inline-start: 4px;
  }
  .case-steps :deep(.ant-steps-item-container) {
    display: flex;
    flex-direction: column;
    align-items: center;
  }
  .case-steps :deep(.ant-steps-item-icon) {
    margin-inline-end: 0;
  }
  .case-steps :deep(.ant-steps-item-content) {
    min-width: 0;
    text-align: center;
  }
  .case-steps :deep(.ant-steps-item-title) {
    padding-inline-end: 0;
    font-size: 12px;
  }
  .case-steps :deep(.ant-steps-item-title::after) {
    display: none;
  }
  .case-steps :deep(.ant-steps-item-description) {
    font-size: 11px;
  }
}
</style>
