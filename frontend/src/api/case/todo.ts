import type { CaseApplicationType } from './application';
import type { CaseFinanceTransactionType } from './finance';
import type { BasePageReq } from '#/framework/api/base.api';

import { requestClient } from '#/framework/api/request';

export type CaseApplicationRequestType = CaseApplicationType;

export interface CaseTodoOpenPayload {
  caseId: string;
  finance?: boolean;
  receiptId?: string;
  requestType?: CaseApplicationRequestType | CaseFinanceTransactionType;
  requestId?: string;
}

export function isCaseApplicationRequestType(value: unknown): value is CaseApplicationRequestType {
  return value === 'contract' || value === 'letter' || value === 'invoice';
}

export function isCaseFinanceTransactionType(value: unknown): value is CaseFinanceTransactionType {
  return value === 'receipt' || value === 'refund' || value === 'invoice_void' || value === 'invoice_refund';
}

export function isCaseTodoRequestType(
  value: unknown,
): value is CaseApplicationRequestType | CaseFinanceTransactionType {
  return isCaseApplicationRequestType(value) || isCaseFinanceTransactionType(value);
}

export interface CaseRiskTodo {
  id: string;
  caseId: string;
  caseNo: string;
  caseTitle: string;
  stageCode: 'intake' | 'contract' | 'closing' | 'receipt'
    | 'contract_application' | 'letter_application' | 'invoice_application' | 'invoice_allocation'
    | 'invoice_allocation_adjustment';
  requestType?: CaseApplicationRequestType | CaseFinanceTransactionType;
  requestId?: string;
  submitterName?: string;
  status: 'pending' | 'approved' | 'rejected' | 'agreed' | 'issued';
  submittedAt?: string;
  reviewedAt?: string;
}

export function getCaseRiskTodoOpenPayload(record: CaseRiskTodo): CaseTodoOpenPayload {
  if (record.stageCode === 'receipt') {
    if (isCaseFinanceTransactionType(record.requestType)) {
      return {
        caseId: record.caseId,
        finance: true,
        requestType: record.requestType,
        requestId: record.requestId || record.id,
      };
    }
    return { caseId: record.caseId, finance: true, receiptId: record.id };
  }
  const applicationTypes: Partial<Record<CaseRiskTodo['stageCode'], CaseApplicationRequestType>> = {
    contract_application: 'contract', letter_application: 'letter', invoice_application: 'invoice',
    invoice_allocation: 'invoice', invoice_allocation_adjustment: 'invoice',
  };
  const requestType = isCaseApplicationRequestType(record.requestType)
    ? record.requestType : applicationTypes[record.stageCode];
  return {
    caseId: record.caseId,
    requestType,
    requestId: requestType ? record.requestId || record.id : undefined,
  };
}

export interface CaseRiskTodoPage {
  records: CaseRiskTodo[];
  total: number;
}

export interface CaseRiskTodoPageRequest extends BasePageReq {
  done: boolean;
}

export const pageCaseRiskTodos = (params: CaseRiskTodoPageRequest) =>
  requestClient.post<CaseRiskTodoPage>('/case/todo/page', params);
