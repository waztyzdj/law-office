import type { CaseRiskTodo } from '#/api/case/todo';
import type {
  FilterCondition,
  SelectOption,
  TableColumnsResult,
  TablePaginationConfig,
} from '#/composables/Table';
import type { Ref } from 'vue';

import { h } from 'vue';

import { Button, Tag } from 'ant-design-vue';

import { getCaseRiskTodoOpenPayload } from '#/api/case/todo';
import { defineTableColumns } from '#/composables/Table';

const stageLabels: Record<CaseRiskTodo['stageCode'], string> = {
  intake: '成案审核',
  contract: '合同审核',
  closing: '结案审核',
  receipt: '财务收支',
  contract_application: '合同申请',
  letter_application: '函件申请',
  invoice_application: '发票申请',
  invoice_allocation: '发票分配确认',
  invoice_allocation_adjustment: '发票分配调整',
};

const stageOptions: SelectOption[] = Object.entries(stageLabels).map(
  ([value, label]) => ({ label, value }),
);

const statusLabels: Record<CaseRiskTodo['status'], string> = {
  pending: '待处理',
  approved: '已通过',
  rejected: '已退回',
  agreed: '已同意',
  issued: '已开票',
};

const todoStatusOptions: SelectOption[] = [
  { label: statusLabels.pending, value: 'pending' },
];
const doneStatusValues: Array<Exclude<CaseRiskTodo['status'], 'pending'>> = [
  'approved',
  'rejected',
  'agreed',
  'issued',
];
const doneStatusOptions: SelectOption[] = doneStatusValues.map((value) => ({
  label: statusLabels[value],
  value,
}));

type CaseTodoColumnEvent = (event: 'open', record: CaseRiskTodo) => void;

function getActionLabel(record: CaseRiskTodo, done: boolean) {
  if (done) return '查看详情';
  if (record.stageCode === 'receipt') {
    switch (record.requestType) {
      case 'receipt': return '确认收款';
      case 'refund': return '审核退费';
      case 'invoice_void': return '审核退票';
      case 'invoice_refund': return '审核退票退费';
      default: return '审核财务申请';
    }
  }
  if (record.stageCode === 'invoice_allocation') return '确认分配';
  if (record.stageCode === 'invoice_allocation_adjustment') return '调整分配';
  return getCaseRiskTodoOpenPayload(record).requestType ? '办理' : '办理审核';
}

function getStageLabel(record: CaseRiskTodo) {
  if (record.stageCode !== 'receipt') return stageLabels[record.stageCode] ?? record.stageCode;
  switch (record.requestType) {
    case 'receipt': return '收费确认';
    case 'refund': return '退费审核';
    case 'invoice_void': return '退票审核';
    case 'invoice_refund': return '退票退费审核';
    default: return stageLabels.receipt;
  }
}

function getStatusColor(record: CaseRiskTodo) {
  if (['approved', 'agreed', 'issued'].includes(record.status)) {
    return 'success';
  }
  if (record.status === 'rejected') return 'error';
  return 'processing';
}

export function getCaseRiskTodoColumns(
  filterState: Ref<Record<string, FilterCondition | unknown>>,
  emit: CaseTodoColumnEvent,
  pagination: TablePaginationConfig,
  done: boolean,
): TableColumnsResult {
  const columns = [
    {
      dataIndex: 'caseNo',
      options: { sorter: false, width: 220 },
      title: '案件编号',
    },
    {
      dataIndex: 'caseTitle',
      options: { sorter: false, width: 340 },
      title: '案件名称',
    },
    {
      dataIndex: 'stageCode',
      options: {
        columnType: 'select' as const,
        customRender: ({ record }: { record: CaseRiskTodo }) =>
          getStageLabel(record),
        selectOptions: stageOptions,
        sorter: false,
        width: 150,
      },
      title: '事项',
    },
    {
      dataIndex: 'submitterName',
      options: { sorter: false, width: 130 },
      title: '提交人',
    },
    {
      dataIndex: 'submittedAt',
      options: {
        align: 'center' as const,
        columnType: 'datetime' as const,
        sorter: false,
        width: 180,
      },
      title: '提交时间',
    },
    ...(done
      ? [
          {
            dataIndex: 'reviewedAt',
            options: {
              align: 'center' as const,
              columnType: 'datetime' as const,
              sorter: false,
              width: 180,
            },
            title: '办理时间',
          },
        ]
      : []),
    {
      dataIndex: 'status',
      options: {
        align: 'center' as const,
        columnType: 'select' as const,
        customRender: ({ record }: { record: CaseRiskTodo }) => {
          if (record.status === 'pending' && record.stageCode === 'invoice_allocation_adjustment') {
            return h(Tag, { color: 'processing' }, () => '待调整');
          }
          const label =
            record.status === 'pending' &&
            (record.stageCode === 'invoice_allocation' ||
              (record.stageCode === 'receipt' && record.requestType === 'receipt'))
              ? '待确认'
              : statusLabels[record.status];
          return h(Tag, { color: getStatusColor(record) }, () => label);
        },
        selectOptions: done ? doneStatusOptions : todoStatusOptions,
        sorter: false,
        width: 110,
      },
      title: '状态',
    },
    {
      dataIndex: 'action',
      options: {
        customRender: ({ record }: { record: CaseRiskTodo }) =>
          h(
            Button,
            {
              type: 'link',
              size: 'small',
              onClick: () => emit('open', record),
            },
            () => getActionLabel(record, done),
          ),
        fixed: 'right' as const,
        hasFilter: false,
        sorter: false,
        width: 120,
      },
      title: '操作',
    },
  ];

  return defineTableColumns<CaseRiskTodo>(
    columns,
    filterState,
    emit,
    pagination,
    {
      minTableWidth: done ? 1390 : 1210,
      tableKey: done ? 'case_done_todo' : 'case_pending_todo',
    },
  );
}
