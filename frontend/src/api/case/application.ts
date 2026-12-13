import type {
  CaseContractApplication,
  CaseContractApplicationAddress,
} from "./contract";
import type { CaseInvoiceRecord, CaseInvoiceSupplement } from "./finance";

import { requestClient } from "#/framework/api/request";

export type CaseApplicationType = "contract" | "letter" | "invoice";
export interface CaseApplicationReview {
  caseId: string;
  caseTitle: string;
  revision: number;
  reviewerUserId?: string;
  reviewerName?: string;
  reviewedAt?: string;
  reviewComment?: string;
  canReview: boolean;
}
export interface ReviewCaseApplicationRequest {
  id: string;
  revision: number;
  result: "approve" | "reject";
  comment?: string;
}
export interface ReviewCaseInvoiceApplicationRequest
  extends ReviewCaseApplicationRequest, CaseInvoiceSupplement {
  invoiceNumber?: string;
  ticketType?: "personal" | "company";
  issuedAt?: string;
}
export interface CaseLetter extends CaseApplicationReview {
  id: string;
  letterType: string;
  letterTitle: string;
  recipientName?: string;
  letterStatus: string;
  remark?: string;
  applicantName?: string;
  appliedAt?: string;
  content?: CaseLetterContent;
  copies?: number;
  deliveryMethod?: "pickup" | "express";
  pickupLocation?: string;
  deliveryRecipientName?: string;
  deliveryRecipientPhone?: string;
  deliveryRecipientAddress?: string;
}
export interface CaseLetterContent {
  clientName?: string;
  lawFirmName?: string;
  lawyerName?: string;
  cause?: string;
  appellant?: string;
  defendantName?: string;
  agencyItem?: string;
  agencyAuthority?: string;
  caseStage?: string;
  recipientOrganization?: string;
  investigationMatter?: string;
  issueDate?: string;
  validUntil?: string;
  lawyerPhone?: string;
  peopleCount?: string;
  specificMatter?: string;
  lawyerContact?: string;
  appraisalMatter?: string;
  existingProblem?: string;
  meetingLocation?: string;
  partyName?: string;
  customContent?: string;
}
export interface CaseLetterApplyItem {
  letterType: string;
  letterTitle?: string;
  content: CaseLetterContent;
  copies: number;
  deliveryMethod: "pickup" | "express";
  pickupLocation?: string;
  deliveryRecipientName?: string;
  deliveryRecipientPhone?: string;
  deliveryRecipientAddress?: string;
  remark?: string;
}
export interface CaseLetterApplyBatchRequest {
  caseId: string;
  revision: number;
  letters: CaseLetterApplyItem[];
}
export interface CaseLetterOptions {
  caseId: string;
  caseTitle: string;
  revision: number;
  canApply: boolean;
  addresses: CaseContractApplicationAddress[];
  defaults: CaseLetterContent;
}
export type CaseContractApplicationDetail = CaseContractApplication &
  CaseApplicationReview & { applicationStatus: string };
export type CaseInvoiceApplicationDetail = CaseInvoiceRecord &
  CaseApplicationReview & {
    generalTaxpayer?: boolean;
    identityNumber?: string;
    contactAddress?: string;
    contactPhone?: string;
    quantity?: number;
    unit?: string;
    specification?: string;
    paid?: boolean;
    payer?: string;
    paidAt?: string;
    email?: string;
    contractId?: string;
    pickupLocation?: string;
    recipientName?: string;
    recipientPhone?: string;
    province?: string;
    city?: string;
    district?: string;
    detailAddress?: string;
    postalCode?: string;
    financeRemark?: string;
    remark?: string;
  };
export const applicationStatusLabels: Record<string, string> = {
  pending: "待审核",
  approved: "已通过",
  rejected: "不通过",
  issued: "已出具",
  canceled: "已取消",
  voided: "已作废",
  confirmed: "已确认",
};
export const listCaseContractApplications = (caseId: string) =>
  requestClient.post<CaseContractApplicationDetail[]>(
    "/case/contract/application/list",
    { caseId },
  );
export const getCaseContractApplication = (id: string) =>
  requestClient.post<CaseContractApplicationDetail>(
    "/case/contract/application/detail",
    { id },
  );
export const getCaseLetterOptions = (id: string) =>
  requestClient.post<CaseLetterOptions>("/case/letter/options", { id });
export const listCaseLetters = (caseId: string) =>
  requestClient.post<CaseLetter[]>("/case/letter/list", { caseId });
export const getCaseLetter = (id: string) =>
  requestClient.post<CaseLetter>("/case/letter/detail", { id });
export const applyCaseLetter = (request: {
  caseId: string;
  revision: number;
  letterType: string;
  letterTitle: string;
  recipientName?: string;
  remark?: string;
}) => requestClient.post<CaseLetter>("/case/letter/apply", request);
export const applyCaseLetters = (request: CaseLetterApplyBatchRequest) =>
  requestClient.post<CaseLetter[]>("/case/letter/applyBatch", request);
export const saveCaseLetterAddress = (
  request: CaseContractApplicationAddress & { caseId: string },
) =>
  requestClient.post<CaseContractApplicationAddress>(
    "/case/letter/address/save",
    request,
  );
export const getCaseInvoiceApplication = (id: string) =>
  requestClient.post<CaseInvoiceApplicationDetail>(
    "/case/finance/invoice/detail",
    { id },
  );
export const reviewCaseApplication = (
  type: "contract" | "letter",
  request: ReviewCaseApplicationRequest,
) =>
  requestClient.post(
    type === "contract"
      ? "/case/contract/application/review"
      : "/case/letter/review",
    request,
  );
export const reviewCaseInvoiceApplication = (
  request: ReviewCaseInvoiceApplicationRequest,
  invoiceFile?: File,
) => {
  const formData = new FormData();
  Object.entries(request).forEach(([key, value]) => {
    if (Array.isArray(value)) {
      if (value.length === 0) formData.append(key, "");
      value.forEach((item) => formData.append(key, item));
    } else if (value !== undefined && value !== null) {
      formData.append(key, String(value));
    }
  });
  if (invoiceFile) formData.append("file", invoiceFile);
  return requestClient.post<CaseInvoiceApplicationDetail>(
    "/case/finance/invoice/review",
    formData,
    { headers: { "Content-Type": "multipart/form-data" } },
  );
};
