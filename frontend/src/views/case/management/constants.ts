import type {
  Cause,
  CaseStatus,
  CurrentCaseStatus,
  CaseType,
  CauseCategory,
  CaseClosureMaterialPurpose,
  IntakeFeeMethod,
  MemberRole,
  Party,
} from '#/api/case/management';

export function options<T extends string>(labels: Record<T, string>) {
  return (Object.keys(labels) as T[]).map((value) => ({
    value,
    label: labels[value],
  }));
}
export const caseTypes: Record<CaseType, string> = {
  criminal: '刑事案件',
  civil: '民事案件',
  administrative: '行政案件',
  arbitration: '仲裁案件',
  non_litigation: '非诉案件',
  legal_adviser: '法律顾问',
  bid_entry: '投标入库',
};
export const caseStatus: Record<CaseStatus, string> = {
  draft: '草稿',
  risk_review: '风控待审核',
  intake_rejected: '风控审核退回',
  intake_approved: '成案审核通过',
  contract_pending: '合同待审核',
  contract_approved: '合同审核通过',
  contract_rejected: '合同审核退回',
  contract_changing: '合同变更中',
  contract_terminating: '合同解除中',
  contract_effective: '合同生效',
  contract_terminated: '合同解除',
  close_risk_pending: '结案审核中',
  close_finance_pending: '结案审核中（历史状态）',
  close_rejected: '结案审核拒绝',
  closed_unarchived: '待归档',
  archive_pending: '归档处理中（历史状态）',
  processing: '办理中',
  closing: '结案审核',
  archived: '已归档',
  canceled: '已取消',
};
export const caseStatusFilter: Pick<Record<CaseStatus, string>, CurrentCaseStatus> = {
  draft: caseStatus.draft,
  risk_review: caseStatus.risk_review,
  intake_rejected: caseStatus.intake_rejected,
  intake_approved: caseStatus.intake_approved,
  contract_pending: caseStatus.contract_pending,
  contract_approved: caseStatus.contract_approved,
  contract_rejected: caseStatus.contract_rejected,
  contract_changing: caseStatus.contract_changing,
  contract_terminating: caseStatus.contract_terminating,
  contract_effective: caseStatus.contract_effective,
  contract_terminated: caseStatus.contract_terminated,
  close_risk_pending: caseStatus.close_risk_pending,
  close_rejected: caseStatus.close_rejected,
  closed_unarchived: caseStatus.closed_unarchived,
  archived: caseStatus.archived,
  canceled: caseStatus.canceled,
};
export const typeColors: Record<CaseType, string> = {
  criminal: 'blue',
  civil: 'orange',
  administrative: 'red',
  arbitration: 'purple',
  non_litigation: 'cyan',
  legal_adviser: 'green',
  bid_entry: 'geekblue',
};
export const statusColors: Record<
  CaseStatus,
  'default' | 'processing' | 'success' | 'warning' | 'error'
> = {
  draft: 'default',
  risk_review: 'processing',
  intake_rejected: 'error',
  intake_approved: 'success',
  contract_pending: 'processing',
  contract_approved: 'success',
  contract_rejected: 'error',
  contract_changing: 'warning',
  contract_terminating: 'warning',
  contract_effective: 'success',
  contract_terminated: 'default',
  close_risk_pending: 'processing',
  close_finance_pending: 'processing',
  close_rejected: 'error',
  closed_unarchived: 'success',
  archive_pending: 'processing',
  processing: 'success',
  closing: 'warning',
  archived: 'default',
  canceled: 'default',
};
export const sourceTypes = { personal: '个人案源', public: '公共案源' };
/** 按委托阶段在表单中的法律程序顺序排列。 */
export const litigationStageOrder = [
  'pre_litigation_preservation',
  'arbitration',
  'jurisdiction_objection',
  'first_instance',
  'second_instance',
  'protest',
  'retrial',
  'litigation_preservation',
  'execution',
  'execution_objection',
  'civil_supervision',
  'special_procedure',
] as const;
export const litigationStages: Record<string, string> = {
  pre_litigation_preservation: '诉前保全',
  arbitration: '仲裁阶段',
  jurisdiction_objection: '管辖权异议阶段',
  first_instance: '一审',
  second_instance: '二审',
  protest: '抗诉阶段',
  retrial: '再审',
  litigation_preservation: '诉讼保全',
  execution: '执行',
  execution_objection: '执行异议阶段',
  civil_supervision: '民事监督',
  special_procedure: '特殊程序',
};
const litigationStageRanks = new Map(
  litigationStageOrder.map((stage, index): [string, number] => [stage, index]),
);

/** 统一新旧案件的委托阶段显示顺序，未知编码保留在末尾。 */
export function sortLitigationStages(stages?: readonly string[] | null) {
  return (stages ?? [])
    .map((stage, index) => ({
      stage,
      index,
      rank: litigationStageRanks.get(stage) ?? litigationStageOrder.length,
    }))
    .sort((left, right) => left.rank - right.rank || left.index - right.index)
    .map(({ stage }) => stage);
}
export const feeMethods: Record<IntakeFeeMethod, string> & Record<string, string> = {
  one_time: '一次性收费',
  annual: '按年度收费',
  installment: '分期收费',
  hourly: '计时收费',
  per_item: '计件收费',
  risk_agency: '风险代理',
  semi_risk_agency: '半风险代理',
  other: '其他',
};
export const memberRoles: Record<MemberRole, string> = {
  lead_lawyer: '主办律师',
  co_lawyer: '协办律师',
  legal_assistant: '律师助理',
  business_manager: '业务员',
  source_provider: '案源提供人',
};
export const invoiceAllocationRoles: Record<string, string> = { ...memberRoles, other: '其他' };
export const partyRoles: Record<string, string> = {
  entrusting: '委托人',
  criminal_suspect: '犯罪嫌疑人',
  relative_opponent: '利益相对方',
  interested_party: '利害关系人',
};
export const partyTypes: Record<string, string> = {
  person: '个人',
  company: '企业',
  government: '政府',
  social_org_other: '社会组织及其他',
};
export const criminalTypes: Record<string, string> = {
  defense: '刑事辩护',
  victim_representation: '刑事代理（代理被害人）',
  civil_victim: '刑事附带民事（被害人委托）',
  civil_defendant: '刑事附带民事（被告人委托）',
};
export const categories: Record<CauseCategory, string> = {
  criminal: '刑事案由',
  civil: '民事案由',
  administrative: '行政案由',
  arbitration: '仲裁案由',
  non_litigation_project: '非诉项目类型',
};
export const purposes: Record<string, string> = {
  conflict_waiver: '利益冲突豁免',
  contract: '合同',
  party_import: '当事人导入材料',
  other: '其他说明材料',
};
export const closureMaterialSections: Array<{
  id: string;
  title: string;
  purpose: CaseClosureMaterialPurpose;
}> = [
  { id: 'closure-fee-receipts', title: '收费凭证', purpose: 'closure_fee_receipt' },
  { id: 'closure-materials', title: '案件主要材料', purpose: 'closure_main_material' },
  { id: 'closure-result-documents', title: '案件结果文书', purpose: 'closure_result_document' },
  { id: 'closure-report', title: '结案报告', purpose: 'closure_report' },
  { id: 'closure-form', title: '结案呈批表', purpose: 'closure_form' },
  { id: 'closure-other', title: '其他结案文档', purpose: 'closure_other' },
];
export const hasCause = (type: CaseType) => type in categories;

/** 根据案件角色和分类生成案件名称，保存时由后端再次生成并校验。 */
export function generateCaseTitle(
  type: CaseType,
  values: { causeId?: string; parties?: Party[]; projectName?: string },
  causes: Cause[],
) {
  if (type === 'non_litigation' || type === 'bid_entry') {
    return values.projectName?.trim() ?? '';
  }

  const partyNames = (relationType: string) =>
    [...new Set(
      (values.parties ?? [])
        .filter((party) => party.relationType === relationType)
        .map((party) => party.partyName.trim())
        .filter(Boolean),
    )].join('、');
  const entrustingNames = partyNames('entrusting');

  if (type === 'legal_adviser') {
    return entrustingNames ? `${entrustingNames}法律顾问` : '';
  }

  const opponentNames = partyNames('relative_opponent');
  const causeName = causes.find((cause) => cause.id === values.causeId)?.causeName;
  if (type === 'criminal') {
    const suspectNames = partyNames('criminal_suspect');
    if (!suspectNames || !causeName) return '';
    return `${suspectNames}涉嫌“${causeName}”`;
  }
  if (!entrustingNames || !opponentNames || !causeName) return '';
  return `${entrustingNames}与${opponentNames}${causeName}${type === 'civil' ? '案' : ''}`;
}

const idCardWeights = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2];
const idCardChecks = '10X98765432';

function idCardCheckCharacter(first17: string) {
  const checksum = [...first17].reduce(
    (sum, digit, index) => sum + Number(digit) * idCardWeights[index]!,
    0,
  );
  return idCardChecks[checksum % 11];
}

/** 校验居民身份证号码的出生日期及校验位，同时兼容旧版15位号码。 */
export function isValidIdCard(value: string) {
  const normalized = value.trim().toUpperCase();
  const idCard = /^\d{15}$/.test(normalized)
    ? (() => {
        const first17 = `${normalized.slice(0, 6)}19${normalized.slice(6)}`;
        return `${first17}${idCardCheckCharacter(first17)}`;
      })()
    : normalized;
  if (!/^\d{17}[\dX]$/.test(idCard)) return false;

  const year = Number(idCard.slice(6, 10));
  const month = Number(idCard.slice(10, 12));
  const day = Number(idCard.slice(12, 14));
  const birthDate = new Date(Date.UTC(year, month - 1, day));
  if (
    birthDate.getUTCFullYear() !== year ||
    birthDate.getUTCMonth() !== month - 1 ||
    birthDate.getUTCDate() !== day
  ) {
    return false;
  }

  return idCard[17] === idCardCheckCharacter(idCard.slice(0, 17));
}
