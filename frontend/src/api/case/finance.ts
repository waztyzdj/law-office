import { requestClient } from '#/framework/api/request';

export interface CaseFinanceSummary {
  feeMethod?: string;
  cumulativeReceivable: number;
  cumulativeReceived: number;
  cumulativeRefunded: number;
  actualReceived: number;
  cumulativeInvoiced: number;
  payableReserve: number;
  paidReserve: number;
  supplement?: string;
}

export interface CaseFinanceTransaction {
  id: string;
  feeType: string;
  amount: number;
  transactionType: string;
  transactionStatus: string;
  approvalStatus?: string;
  settlementStatus?: string;
  counterpartyName?: string;
  accountNumberSnapshot?: string;
  bankName?: string;
  paymentMethod?: string;
  invoiceStatus?: string;
  invoiceId?: string;
  voidAmount?: number;
  approvalReference?: string;
  refundReason?: string;
  reviewerName?: string;
  reviewedAt?: string;
  reviewComment?: string;
  reserveAmount?: number;
  reserveFlag?: number;
  applicantName?: string;
  applicantUserId?: string;
  createTime?: string;
  submittedAt?: string;
  occurredAt?: string;
  confirmedName?: string;
  confirmedAt?: string;
  remark?: string;
  canEdit?: boolean;
  canDelete?: boolean;
  canReview?: boolean;
}

export interface CaseFinanceDetail {
  caseId: string;
  revision: number;
  summary: CaseFinanceSummary;
  transactions: CaseFinanceTransaction[];
  pendingReceipts: CaseFinanceTransaction[];
  pendingTransactions?: CaseFinanceTransaction[];
  approvedTransactions?: CaseFinanceTransaction[];
  rejectedTransactions?: CaseFinanceTransaction[];
  invoices: CaseInvoiceRecord[];
  canSubmitReceipt: boolean;
  canConfirmReceipt: boolean;
  canSubmitTransaction?: boolean;
  canSubmitAdjustment?: boolean;
  canReviewTransaction?: boolean;
  canCompleteTransaction?: boolean;
  canViewFinancialTotals: boolean;
  currentUserId: string;
  canCompleteReservePayment: boolean;
}

export interface CaseInvoicePartyOption {
  id: string;
  name: string;
  partyType: 'person' | 'company' | 'government' | 'social_org_other';
  identityNumber?: string;
}

export interface CaseInvoiceContractOption {
  id: string;
  name: string;
}

export interface CaseInvoiceOptions {
  caseId: string;
  caseTitle: string;
  revision: number;
  parties: CaseInvoicePartyOption[];
  contracts: CaseInvoiceContractOption[];
  addresses: CaseInvoiceAddress[];
  currentUserId: string;
  allocationMembers: CaseInvoiceAllocationMember[];
  unlinkedReceipts?: CaseInvoiceReceiptOption[];
}

export interface CaseInvoiceReviewOptions {
  contracts: CaseInvoiceContractOption[];
  unlinkedReceipts: CaseInvoiceReceiptOption[];
  addresses: CaseInvoiceAddress[];
}

export interface CaseInvoiceReceiptOption {
  id: string;
  amount: number;
  counterpartyName?: string;
  occurredAt?: string;
}

export interface CaseInvoiceSupplement {
  paid?: boolean;
  payer?: string;
  paidAt?: string;
  email?: string;
  contractId?: string;
  receiptIds?: string[];
  collectionMethod?: 'pickup' | 'courier';
  pickupLocation?: string;
  recipientName?: string;
  recipientPhone?: string;
  province?: string;
  city?: string;
  district?: string;
  detailAddress?: string;
  postalCode?: string;
}

export interface CaseInvoiceAllocationPayment {
  id: string;
  amount: number;
  reserveFlag: boolean;
  occurredAt: string;
  remark?: string;
  operatorName?: string;
}

export interface CaseInvoiceAllocationMember {
  id: string;
  name: string;
  relationType: 'lead_lawyer' | 'co_lawyer' | 'legal_assistant';
  contact?: string;
}

export interface CaseInvoiceAllocation {
  id?: string;
  caseId?: string;
  invoiceId?: string;
  subjectType?: string;
  subjectId: string;
  subjectName: string;
  contact?: string;
  allocationRatio?: number;
  allocationAmount?: number;
  payableTotal?: number;
  paidTotal?: number;
  reservePayable?: number;
  reservePaid?: number;
  remainingRegular?: number;
  remainingReserve?: number;
  consentStatus?: string;
  consentAt?: string;
  consentComment?: string;
  canConfirm?: boolean;
  payments?: CaseInvoiceAllocationPayment[];
}

export interface CaseInvoiceApplyRequest extends CaseInvoiceSupplement {
  caseId: string;
  revision: number;
  partyId: string;
  identityNumber: string;
  generalTaxpayer: boolean;
  contactAddress: string;
  contactPhone: string;
  amount: number;
  allocationMode: 'ratio' | 'amount';
  allocations: Array<{ subjectId: string; ratio?: number; amount?: number }>;
  serviceItem: string;
  quantity: number;
  unit?: string;
  specification?: string;
  remark?: string;
  financeRemark?: string;
}

export interface ResubmitCaseInvoiceAllocationRequest {
  id: string;
  revision: number;
  allocationMode: CaseInvoiceApplyRequest['allocationMode'];
  allocations: CaseInvoiceApplyRequest['allocations'];
}

export interface CaseInvoiceRecord {
  id: string;
  revision?: number;
  caseId?: string;
  invoiceTitle: string;
  invoiceAmount: number;
  serviceItem?: string;
  invoiceStatus: string;
  appliedAt?: string;
  applicantName?: string;
  collectionMethod?: 'pickup' | 'courier';
  invoiceNumber?: string;
  invoiceType?: string;
  ticketType?: string;
  issuedAt?: string;
  allocationMode?: 'ratio' | 'amount';
  allocations?: CaseInvoiceAllocation[];
  canConfirmAllocation?: boolean;
  canResubmitAllocation?: boolean;
  canEditIssueInfo?: boolean;
  canRegisterPayment?: boolean;
  canDownload?: boolean;
  invoiceFileName?: string;
  invoiceFileNo?: string;
  receivableAmount?: number;
  receivedAmount?: number;
  allocatedReceiptAmount?: number;
  receiptIds?: string[];
}

export interface UpdateCaseInvoiceIssueRequest {
  id: string;
  revision: number;
  invoiceNumber: string;
  ticketType: 'personal' | 'company';
  issuedAt: string;
}

export type CaseFinanceTransactionType = 'receipt' | 'refund' | 'invoice_void' | 'invoice_refund';

export interface SubmitCaseFinanceTransactionRequest {
  caseId: string;
  revision: number;
  transactionType: CaseFinanceTransactionType;
  amount: number;
  feeType?: string;
  counterpartyName: string;
  accountNumberSnapshot?: string;
  bankName?: string;
  occurredAt?: string;
  paymentMethod?: string;
  invoiceStatus?: string;
  invoiceId?: string;
  voidAmount?: number;
  reserveFlag?: 0 | 1;
  reserveAmount?: number;
  approvalReference?: string;
  refundReason?: string;
  idempotencyKey: string;
  remark?: string;
}

export interface UpdateCaseFinanceTransactionRequest extends Omit<SubmitCaseFinanceTransactionRequest,
  'idempotencyKey' | 'transactionType' | 'counterpartyName'> {
  transactionId: string;
  counterpartyName?: string;
}

export interface ReviewCaseFinanceTransactionRequest {
  caseId: string;
  revision: number;
  transactionId: string;
  result: 'approve' | 'reject';
  comment?: string;
}

export interface CompleteCaseFinanceTransactionRequest {
  caseId: string;
  revision: number;
  transactionId: string;
  occurredAt: string;
}

export interface CompleteCaseReservePaymentRequest {
  caseId: string;
  revision: number;
  allocationId: string;
  amount: number;
  occurredAt: string;
  remark?: string;
  reserveFlag?: boolean;
  idempotencyKey?: string;
}

export interface CaseInvoiceAddress {
  id?: string;
  recipientName: string;
  recipientPhone: string;
  province: string;
  city: string;
  district: string;
  detailAddress: string;
  postalCode?: string;
  defaultFlag: boolean;
}

export const getCaseFinance = (id: string) =>
  requestClient.post<CaseFinanceDetail>('/case/finance/detail', { id });

export const submitCaseReceipt = (request: {
  caseId: string;
  revision: number;
  feeType: 'lawyer_fee';
  amount: number;
  idempotencyKey: string;
  remark?: string;
}) => requestClient.post<CaseFinanceDetail>('/case/finance/receipt/submit', request);

export const confirmCaseReceipt = (request: {
  caseId: string;
  revision: number;
  transactionId: string;
}) => requestClient.post<CaseFinanceDetail>('/case/finance/receipt/confirm', request);

export const getCaseInvoiceOptions = (id: string) =>
  requestClient.post<CaseInvoiceOptions>('/case/finance/invoice/options', { id });

export const getCaseInvoiceReviewOptions = (id: string) =>
  requestClient.post<CaseInvoiceReviewOptions>('/case/finance/invoice/review/options', { id });

export const applyCaseInvoice = (request: CaseInvoiceApplyRequest) =>
  requestClient.post<CaseInvoiceRecord>('/case/finance/invoice/apply', request);

export const resubmitCaseInvoiceAllocation = (request: ResubmitCaseInvoiceAllocationRequest) =>
  requestClient.post<CaseInvoiceRecord>('/case/finance/invoice/allocation/resubmit', request);

export const listCaseInvoices = (id: string) =>
  requestClient.post<CaseInvoiceRecord[]>('/case/finance/invoice/list', { id });

export const updateCaseInvoiceIssue = (request: UpdateCaseInvoiceIssueRequest, file?: File) => {
  const url = '/case/finance/invoice/issue';
  return file
    ? requestClient.upload<CaseInvoiceRecord>(url, { ...request, file })
    : requestClient.post<CaseInvoiceRecord>(url, request);
};

export const downloadCaseInvoice = (id: string) =>
  requestClient.download<Blob>(`/case/finance/invoice/download/${encodeURIComponent(id)}`);

export const saveCaseInvoiceAddress = (request: CaseInvoiceAddress & { caseId: string }) =>
  requestClient.post<CaseInvoiceAddress>('/case/finance/invoice/address/save', request);

export const submitCaseFinanceTransaction = (request: SubmitCaseFinanceTransactionRequest) =>
  requestClient.post<CaseFinanceDetail>('/case/finance/transaction/submit', request);

export const updateCaseFinanceTransaction = (request: UpdateCaseFinanceTransactionRequest) =>
  requestClient.post<CaseFinanceDetail>('/case/finance/transaction/update', request);

export const deleteCaseFinanceTransaction = (request: {
  caseId: string;
  revision: number;
  transactionId: string;
}) => requestClient.post<CaseFinanceDetail>('/case/finance/transaction/delete', request);

export const reviewCaseFinanceTransaction = (request: ReviewCaseFinanceTransactionRequest) =>
  requestClient.post<CaseFinanceDetail>('/case/finance/transaction/review', request);

export const completeCaseFinanceTransaction = (request: CompleteCaseFinanceTransactionRequest) =>
  requestClient.post<CaseFinanceDetail>('/case/finance/transaction/complete', request);

export const confirmCaseInvoiceAllocation = (request: {
  id: string;
  result: 'agreed' | 'rejected';
  comment?: string;
}) => requestClient.post<CaseInvoiceRecord>('/case/finance/invoice/allocation/confirm', request);

export const completeCaseReservePayment = (request: CompleteCaseReservePaymentRequest) =>
  requestClient.post<CaseFinanceDetail>('/case/finance/reserve/complete', request);
