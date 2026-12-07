import { requestClient } from '#/framework/api/request';

export type CaseContractType = 'preliminary' | 'formal';

export interface CaseContractFile {
  id: string;
  fileId: string | null;
  fileNo?: string;
  fileName: string;
  applicantName?: string;
  appliedAt?: string;
  contractStatus: string;
  contractType: CaseContractType;
  contractVersion: number;
  fileSize?: number;
  contentType?: string;
}

export interface CaseContractDetail {
  caseId: string;
  revision: number;
  preliminaryContracts: CaseContractFile[];
  formalContracts: CaseContractFile[];
  canUploadPreliminary: boolean;
  canUploadFormal: boolean;
  canSubmit: boolean;
  canApprove: boolean;
  canReject: boolean;
}

export interface CaseContractApplication {
  id: string;
  contractId: string;
  fileName: string;
  copies: number;
  deliveryMethod: 'pickup' | 'express';
  pickupLocation?: string;
  recipientName?: string;
  recipientPhone?: string;
  recipientAddress?: string;
  remark?: string;
  applicantName?: string;
  appliedAt?: string;
  canDownload: boolean;
}

export interface CaseContractApplicationAddress {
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

export interface CaseContractApplicationOptions {
  caseId: string;
  caseTitle: string;
  revision: number;
  pickupLocation: string;
  templates: Array<{ id: string; name: string; contractType: CaseContractType }>;
  addresses: CaseContractApplicationAddress[];
  applications: CaseContractApplication[];
  canApply: boolean;
}

export const getCaseContracts = (id: string) =>
  requestClient.post<CaseContractDetail>('/case/contract/detail', { id });

export const uploadCaseContract = (request: {
  caseId: string;
  revision: number;
  contractType: CaseContractType;
  file: File;
}) => requestClient.upload<CaseContractDetail>('/case/contract/upload', request);

export const submitCaseContract = (request: {
  caseId: string;
  revision: number;
}) => requestClient.post<CaseContractDetail>('/case/contract/submit', request);

export const approveCaseContract = (request: {
  caseId: string;
  revision: number;
  comment?: string;
}) => requestClient.post<CaseContractDetail>('/case/contract/approve', request);

export const rejectCaseContract = (request: {
  caseId: string;
  revision: number;
  comment: string;
}) => requestClient.post<CaseContractDetail>('/case/contract/reject', request);

export const getCaseContractApplicationOptions = (caseId: string) =>
  requestClient.post<CaseContractApplicationOptions>('/case/contract/application/options', { id: caseId });

export const applyCaseContract = (request: {
  caseId: string;
  revision: number;
  contractId: string;
  contractType: 'formal';
  copies: number;
  remark?: string;
  deliveryMethod: 'pickup' | 'express';
  recipientName?: string;
  recipientPhone?: string;
  recipientAddress?: string;
}) => requestClient.post<CaseContractApplication>('/case/contract/application/apply', request);

export const saveCaseContractApplicationAddress = (request: CaseContractApplicationAddress & { caseId: string }) =>
  requestClient.post<CaseContractApplicationAddress>('/case/contract/application/address/save', request);

export const downloadCaseContractApplication = (applicationId: string) =>
  requestClient.download<Blob>(`/case/contract/application/download/${encodeURIComponent(applicationId)}`);
