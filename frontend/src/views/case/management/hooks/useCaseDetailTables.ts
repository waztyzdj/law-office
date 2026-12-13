import type { Ref } from 'vue';
import type { TableColumnsType } from 'ant-design-vue';
import type {
  CaseDetail,
  CaseLifecycleActionRecord,
  CaseLifecycleDetail,
  History,
} from '#/api/case/management';

import { computed } from 'vue';

import { partyRoles, partyTypes } from '../constants';

const actionTitles: Record<string, string> = {
  create: '创建草稿', edit: '编辑草稿', delete: '删除草稿',
  import_parties: '导入当事人', change_members: '变更参与人员',
  work_record_create: '新增办案记录', work_record_edit: '编辑办案记录', work_record_delete: '删除办案记录',
  edit_draft: '编辑草稿', intake_collect: '收案', intake_save: '保存收案资料', intake_submit: '提交风控审核',
  intake_approve: '风控审核通过', intake_reject: '风控审核退回', risk_opinion_save: '填写风控意见', finance_opinion_save: '填写财务意见',
  contract_upload_preliminary: '上传预审合同', contract_upload_formal: '上传正式合同', contract_approve: '合同审核通过', contract_reject: '合同审核退回',
  intake_withdraw: '撤销风控审核', contract_apply: '申请合同', contract_submit: '提交合同审核',
  contract_withdraw: '撤销合同', letter_apply: '申请函件', closure_apply: '申请结案',
  invoice_approve: '发票申请审核通过', invoice_reject: '发票申请审核不通过',
  invoice_allocation_agreed: '分配比例确认', invoice_allocation_rejected: '分配比例确认',
  invoice_allocation_resubmit: '调整发票分配并提交',
  closure_submit: '结案提交', closure_approve: '结案审核通过', closure_reject: '结案审核不通过',
  closure_withdraw: '撤销结案', invoice_apply: '申请发票',
  receipt_record: '财务操作', archive_submit: '提交归档', archive_approve: '归档审核通过',
  case_export: '案件导出', case_cancel: '案件作废',
};
const financeOperationTitles: Record<NonNullable<CaseLifecycleActionRecord['transactionType']>, string> = {
  receipt: '收费',
  refund: '退费',
  invoice_void: '退票',
  invoice_refund: '退费退票',
  reserve_payment: '预留款支付',
  expense: '费用支出',
};
const actionStatuses: Record<string, string> = {
  created: '已创建', submitted: '已提交', pending: '待审核', approved: '已通过', rejected: '已拒绝',
  reviewed: '已审核', issued: '已开票', updated: '已更新', withdrawn: '已撤销',
  completed: '已完成', confirmed: '已确认', canceled: '已取消', failed: '失败',
};
const statusByActionCode: Record<string, string> = {
  intake_reject: '已退回',
  invoice_allocation_agreed: '同意',
  invoice_allocation_rejected: '不同意',
};
const stageTitles: Record<string, string> = {
  intake: '成案审核', contract: '合同审核', closing: '结案审核', archive: '卷宗归档',
};

interface PartyRow {
  key: string;
  name: string;
  role: string;
  type: string;
  idType: string;
  maskedId: string;
  maskedCredit: string;
}
interface LogRow {
  key: string;
  operation: string;
  description: string;
  operator: string;
  stage: string;
  status: string;
  time: string;
}

/** 将案件关系数据转换为只读列表，证件只读取服务端脱敏字段。 */
export function useCaseDetailTables(
  detail: Ref<CaseDetail | undefined>,
  history: Ref<History[]>,
  lifecycle: Ref<CaseLifecycleDetail | undefined>,
) {
  const partyRows = computed<PartyRow[]>(() => (detail.value?.parties ?? []).map((party, index) => ({
    key: `${party.id || index}:${party.relationType}`,
    name: party.partyName,
    role: partyRoles[party.relationType] || party.relationType,
    type: partyTypes[party.partyType] || party.partyType,
    idType: party.idType ? ({ id_card: '身份证', other: '其他' }[party.idType] || party.idType) : '',
    maskedId: party.maskedIdNo || '',
    maskedCredit: party.maskedCreditCode || '',
  })));
  const logRows = computed<LogRow[]>(() => {
    const rows = [
      ...history.value.map((entry) => ({
        operation: actionTitles[entry.operationType] || entry.operationType,
        description: '', operator: entry.operatorName || '',
        stage: '', status: '', time: entry.operateTime || '',
        source: 'change', code: entry.operationType,
      })),
      ...(lifecycle.value?.actionRecords ?? []).map((entry) => ({
        operation: (entry.transactionType && financeOperationTitles[entry.transactionType])
          || actionTitles[entry.actionCode] || entry.actionCode,
        description: entry.remark || '', operator: entry.operatorName || '',
        stage: stageTitles[entry.stageCode] || entry.stageCode,
        status: statusByActionCode[entry.actionCode] || actionStatuses[entry.actionStatus] || '未知状态',
        time: entry.operatedAt || '', source: 'action', code: entry.actionCode,
      })),
    ];
    const occurrences = new Map<string, number>();
    return rows.map(({ source, code, ...row }) => {
      // 两类日志接口没有公开主键，用业务字段和同值序号区分重复记录。
      const identity = JSON.stringify([source, code, row.time, row.operator]);
      const occurrence = occurrences.get(identity) ?? 0;
      occurrences.set(identity, occurrence + 1);
      return { ...row, key: `${identity}:${occurrence}` };
    }).sort((left, right) => right.time.replace('T', ' ').localeCompare(left.time.replace('T', ' ')));
  });

  const partyColumns: TableColumnsType<PartyRow> = [
    { title: '姓名 / 名称', dataIndex: 'name', width: 220, align: 'left' },
    { title: '案件角色', dataIndex: 'role', width: 150, align: 'center' },
    { title: '主体类型', dataIndex: 'type', width: 120, align: 'center' },
    { title: '证件类型', dataIndex: 'idType', width: 110, align: 'center' },
    { title: '证件号码', dataIndex: 'maskedId', width: 180, align: 'left' },
    { title: '统一社会信用代码', dataIndex: 'maskedCredit', width: 200, align: 'left' },
  ];
  const logColumns: TableColumnsType<LogRow> = [
    { title: '操作类型', dataIndex: 'operation', width: 180, align: 'left' },
    { title: '说明', dataIndex: 'description', width: 260, align: 'left' },
    { title: '操作人', dataIndex: 'operator', width: 140, align: 'left' },
    { title: '所属阶段', dataIndex: 'stage', width: 130, align: 'center' },
    { title: '动作状态', dataIndex: 'status', width: 110, align: 'center' },
    { title: '操作时间', dataIndex: 'time', width: 180, align: 'center' },
  ];
  return { partyRows, partyColumns, logRows, logColumns };
}
