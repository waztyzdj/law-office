import type {
  CaseDetail,
  CaseIntakeDetail,
  CaseLifecycleDetail,
} from '#/api/case/management';

const approvedIntakeStatuses = new Set([
  'intake_approved', 'contract_pending', 'contract_approved', 'contract_rejected',
  'contract_changing', 'contract_terminating', 'contract_effective', 'contract_terminated',
  'close_risk_pending', 'close_finance_pending', 'close_rejected', 'closed_unarchived',
  'archive_pending', 'archived', 'processing', 'closing',
]);

/** 后续栏目在成案审核通过后开放；待审和拒绝不能因兼容性阶段摘要误判为通过。 */
export function hasCaseIntakeApproval(detail?: CaseDetail, lifecycle?: CaseLifecycleDetail) {
  const status = lifecycle?.caseStatus ?? detail?.record.caseStatus;
  if (!status || ['draft', 'risk_review', 'intake_rejected'].includes(status)) return false;
  if (approvedIntakeStatuses.has(status)) return true;
  return lifecycle?.stages.some((stage) => stage.stageCode === 'intake'
    && stage.stageStatus === 'approved' && stage.attemptNo > 0) ?? false;
}

/** 收案三组资料必须齐全，选定客户必须仍是本案委托人，按钮才允许提交审核。 */
export function hasSavedCaseIntake(detail?: CaseDetail, intake?: CaseIntakeDetail) {
  if (!detail || !intake || detail.record.id !== intake.caseId) return false;
  const { caseInfo, clientInfo, feeInfo } = intake;
  const hasMoney = (amount: number | null | undefined) =>
    amount != null && Number.isFinite(amount) && amount >= 0;
  return !!(caseInfo?.litigationStages?.length && caseInfo.courtName?.trim()
    && caseInfo.caseDescription?.trim() && caseInfo.overseasLegalService != null
    && clientInfo?.clientPartyId && clientInfo.phone?.trim()
    && detail.parties.some((party) => party.id === clientInfo.clientPartyId && party.relationType === 'entrusting')
    && feeInfo?.feeMethod && hasMoney(feeInfo.targetAmount) && hasMoney(feeInfo.cumulativeReceivable));
}
