import type { CaseFinanceTransactionType } from './finance';

import { requestClient } from '#/framework/api/request';

export type CaseType =
  | 'criminal'
  | 'civil'
  | 'administrative'
  | 'arbitration'
  | 'non_litigation'
  | 'legal_adviser'
  | 'bid_entry';
export type CaseStatus =
  | 'draft'
  | 'risk_review'
  | 'intake_rejected'
  | 'intake_approved'
  | 'contract_pending'
  | 'contract_approved'
  | 'contract_rejected'
  | 'contract_changing'
  | 'contract_terminating'
  | 'contract_effective'
  | 'contract_terminated'
  | 'close_risk_pending'
  | 'close_finance_pending'
  | 'close_rejected'
  | 'closed_unarchived'
  | 'archive_pending'
  | 'processing'
  | 'closing'
  | 'archived'
  | 'canceled';
export type CurrentCaseStatus = Exclude<
  CaseStatus,
  'close_finance_pending' | 'archive_pending' | 'processing' | 'closing'
>;
export type MemberRole =
  | 'lead_lawyer'
  | 'co_lawyer'
  | 'legal_assistant'
  | 'business_manager'
  | 'source_provider';
export type SourceType = 'personal' | 'public';
export type CaseBidStatus = 'won' | 'bidding' | 'lost';
export type CaseScope =
  | 'all'
  | 'mine'
  | 'public'
  | 'history'
  | Exclude<MemberRole, 'source_provider'>;
export type CaseStageCode = 'intake' | 'contract' | 'closing' | 'archive';
export type CauseCategory =
  | 'civil'
  | 'criminal'
  | 'administrative'
  | 'arbitration'
  | 'non_litigation_project';
export interface CaseAdvancedFilters {
  sourceTypes?: SourceType[];
  caseStatuses?: CurrentCaseStatus[];
  currentStage?: CaseStageCode;
  caseSerialNo?: string;
  caseNo?: string;
  caseTitle?: string;
  entrustingName?: string;
  opponentName?: string;
  interestedPartyName?: string;
  criminalSuspectName?: string;
  caseDescription?: string;
  overseasCountries?: string;
  leadLawyerIds?: string[];
  coLawyerIds?: string[];
  legalAssistantIds?: string[];
  receivedFrom?: string;
  receivedTo?: string;
  reviewedFrom?: string;
  reviewedTo?: string;
  closureAppliedFrom?: string;
  closureAppliedTo?: string;
  closureApprovedFrom?: string;
  closureApprovedTo?: string;
  contractEffectiveFrom?: string;
  contractEffectiveTo?: string;
  feeMethod?: IntakeFeeMethod;
  legalAid?: boolean;
}
export interface CaseQuery extends CaseAdvancedFilters {
  pageNum: number;
  pageSize: number;
  scope: CaseScope;
  caseType?: CaseType;
  caseStatus?: CaseStatus;
  sourceType?: SourceType;
  keyword?: string;
  sortBy: 'created' | 'updated' | 'receivable' | 'received';
  ascending: boolean;
}
export interface Member {
  userId: string;
  relationType: MemberRole;
  userName?: string;
}
export interface Party {
  id?: string;
  relationType: string;
  partyType: string;
  partyName: string;
  idType?: string;
  idNo?: string;
  unifiedSocialCreditCode?: string;
  maskedIdNo?: string;
  maskedCreditCode?: string;
}
export interface CaseFields {
  caseTitle: string;
  caseType: CaseType;
  sourceType: SourceType;
  causeId?: string;
  sourceDepartId?: string;
  marketDepartId?: string;
  criminalType?: string;
  projectTypeId?: string;
  projectName?: string;
  remark?: string;
  bidStatus?: CaseBidStatus | null;
  internalProject?: boolean | null;
}
export interface Change {
  id: string;
  revision: number;
}
export interface CaseRecord extends CaseFields, Change {
  caseSerialNo?: string;
  caseNo: string;
  caseStatus: CaseStatus;
  createBy: string;
  createTime: string;
  receiveDate?: string;
  closeDate?: string;
  causeNameSnapshot?: string;
  projectTypeNameSnapshot?: string;
  sourceDepartName?: string;
  marketDepartName?: string;
  leadLawyerName?: string;
  entrustingNames?: string;
  opponentNames?: string;
  interestedPartyNames?: string;
  criminalSuspectNames?: string;
  caseDescription?: string;
  receivedAt?: string;
  stages?: CaseLifecycleStage[];
  cumulativeReceivable?: number;
  cumulativeReceived?: number;
  tenantName?: string;
  creatorName?: string;
}
export interface CaseDetail {
  record: CaseRecord;
  members: Member[];
  parties: Party[];
}
export type IntakeFeeMethod =
  | 'one_time'
  | 'annual'
  | 'installment'
  | 'hourly'
  | 'per_item'
  | 'risk_agency'
  | 'semi_risk_agency'
  | 'other';
export interface CaseIntakeInfo {
  litigationStages: string[];
  legalAid: boolean | null;
  overseasLegalService: boolean | null;
  overseasCountries?: string;
  courtName: string;
  caseDescription: string;
}
export interface CaseIntakeClientInfo {
  clientPartyId: string;
  clientName?: string;
  phone: string;
  email?: string;
  address?: string;
}
export interface CaseIntakeFeeInfo {
  feeMethod: IntakeFeeMethod;
  targetAmount: number | null;
  cumulativeReceivable: number | null;
  supplement?: string;
}
export interface CaseIntakeDetail {
  caseId: string;
  caseNo: string;
  caseStatus: CaseStatus;
  revision: number;
  receivedAt?: string;
  caseInfo: CaseIntakeInfo;
  clientInfo: CaseIntakeClientInfo;
  feeInfo: CaseIntakeFeeInfo;
  entrustingParties: Array<{ id: string; name: string }>;
}
export interface SaveCaseIntakeReq {
  caseId: string;
  revision: number;
  caseInfo: CaseIntakeInfo;
  clientInfo: Omit<CaseIntakeClientInfo, 'clientName'>;
  feeInfo: CaseIntakeFeeInfo;
}
export interface CaseDraft extends CaseFields, Partial<Change> {
  members: Member[];
  parties: Party[];
}
export interface Cause {
  id: string;
  parentId: string;
  causeName: string;
  causeCode: string;
  causeCategory: CauseCategory;
  sortOrder: number;
  status: 'enabled' | 'disabled';
}
export interface CaseFile {
  fileId: string;
  relationId: string;
  fileNo?: string;
  fileName: string;
  bizPurpose?: string;
  createBy?: string;
  createTime?: string;
}
export type CaseClosureMaterialPurpose =
  | 'closure_fee_receipt'
  | 'closure_main_material'
  | 'closure_result_document'
  | 'closure_report'
  | 'closure_form'
  | 'closure_other';
export interface History {
  operationType: string;
  operateTime: string;
  operatorName?: string;
  beforeSnapshot?: string;
  afterSnapshot?: string;
}
export interface CasePage {
  records: CaseRecord[];
  total: number;
  typeCounts: Partial<Record<CaseType, number>>;
}
export type CaseStageStatus =
  | 'not_started'
  | 'draft'
  | 'pending'
  | 'approved'
  | 'rejected'
  | 'withdrawn'
  | 'canceled';
export interface CaseLifecycleStage {
  stageCode: CaseStageCode;
  stageStatus: CaseStageStatus;
  attemptNo: number;
  reviewComment?: string;
  submittedAt?: string;
  reviewedAt?: string;
}
export interface CaseLifecycleAction {
  actionCode: string;
  title: string;
  enabled: boolean;
}
export interface CaseLifecycleActionRecord {
  actionCode: string;
  actionStatus: string;
  transactionType?: CaseFinanceTransactionType | 'expense' | 'reserve_payment' | null;
  stageCode: CaseStageCode;
  operatorName?: string;
  operatedAt?: string;
  remark?: string;
}
export interface CaseOpinion {
  opinion?: string;
  name?: string;
  time?: string;
}
export interface CaseLifecycleDetail {
  caseId: string;
  caseStatus: CaseStatus;
  currentStage: CaseStageCode;
  revision: number;
  stages: CaseLifecycleStage[];
  actions: CaseLifecycleAction[];
  actionRecords: CaseLifecycleActionRecord[];
  riskOpinion?: CaseOpinion;
  financeOpinion?: CaseOpinion;
  canReviewIntake: boolean;
  canReviewClosure: boolean;
  canEditRiskOpinion: boolean;
  canEditFinanceOpinion: boolean;
  canViewOperationLog?: boolean;
  canEditClosureMaterials: boolean;
  lawyerInsight?: string;
}
export const pageCases = (query: CaseQuery) =>
  requestClient.post<CasePage>('/case/page', query);
export const getCase = (id: string) =>
  requestClient.post<CaseDetail>('/case/detail', { id });
export const saveCase = (draft: CaseDraft) =>
  requestClient.post<CaseDetail>('/case/save', draft);
export const getCaseIntake = (id: string) =>
  requestClient.post<CaseIntakeDetail>('/case/intake/detail', { id });
export const getCaseLifecycle = (id: string) =>
  requestClient.post<CaseLifecycleDetail>('/case/lifecycle/detail', { id });
export const executeCaseLifecycleAction = (request: {
  caseId: string;
  revision: number;
  actionCode: string;
  idempotencyKey?: string;
  remark?: string;
}) => requestClient.post<CaseLifecycleDetail>('/case/lifecycle/action', request);
export const reviewCaseIntake = (request: {
  caseId: string;
  revision: number;
  result: 'approve' | 'reject';
  comment?: string;
}) => requestClient.post<CaseLifecycleDetail>('/case/lifecycle/review', request);
export const reviewCaseClosure = (request: {
  caseId: string;
  revision: number;
  result: 'approve' | 'reject';
  comment?: string;
}) => requestClient.post<CaseLifecycleDetail>('/case/closure/review', request);
export const saveCaseOpinion = (request: {
  caseId: string;
  revision: number;
  opinionType: 'risk' | 'finance';
  opinion: string;
}) => requestClient.post<CaseLifecycleDetail>('/case/opinion/save', request);
export const saveCaseClosureInsight = (request: {
  caseId: string;
  revision: number;
  insight: string;
}) => requestClient.post<CaseLifecycleDetail>('/case/closure/insight/save', request);
export const saveCaseIntake = (intake: SaveCaseIntakeReq) =>
  requestClient.post<CaseIntakeDetail>('/case/intake/save', intake);
export const deleteCase = (change: Change) =>
  requestClient.post<void>('/case/delete', change);
export const changeMembers = (change: Change, members: Member[]) =>
  requestClient.post<void>('/case/members/change', { ...change, members });
export const listHistory = (id: string) =>
  requestClient.post<History[]>('/case/history', { id });
export const listCauses = (category?: CauseCategory) =>
  requestClient.post<Cause[]>('/case/cause/list', { category });
export const saveCause = (node: Omit<Cause, 'id'> & { id?: string }) =>
  requestClient.post<Cause>('/case/cause/save', node);
export const deleteCause = (id: string) =>
  requestClient.post<void>('/case/cause/delete', { id });
export const listCaseFiles = (id: string) =>
  requestClient.post<CaseFile[]>('/case/file/list', { id });
export const removeCaseFile = (id: string) =>
  requestClient.post<void>('/case/file/unbind', { id });
export const downloadCaseFile = (id: string) =>
  requestClient.download<Blob>(`/case/file/download/${encodeURIComponent(id)}`);
export const downloadPartyTemplate = () =>
  requestClient.download<Blob>('/case/parties/template');
export function uploadCaseFile(caseId: string, file: File, bizPurpose: string) {
  return requestClient.upload<CaseFile>('/case/file/upload', { caseId, file, bizPurpose });
}
export function importParties(change: Change, file: File) {
  return requestClient.upload<void>('/case/parties/import', {
    caseId: change.id,
    revision: change.revision,
    file,
  });
}
