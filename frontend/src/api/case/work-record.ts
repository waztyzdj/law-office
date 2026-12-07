import type { CaseFile } from './management';

import { requestClient } from '#/framework/api/request';

export interface CaseWorkRecordMaterial extends CaseFile {
  fileSize?: number;
  fileType?: string;
}

export interface CaseWorkRecord {
  id: string;
  caseId: string;
  workDate: string;
  content: string;
  creatorUserId: string;
  creatorName?: string;
  revision: number;
  materials: CaseWorkRecordMaterial[];
  canEdit: boolean;
  canDelete: boolean;
}

export interface CaseWorkRecordList {
  caseId: string;
  canAdd: boolean;
  records: CaseWorkRecord[];
}

export interface SaveCaseWorkRecordRequest {
  id?: string;
  caseId: string;
  workDate: string;
  content: string;
  revision?: number;
  retainedRelationIds: string[];
}

export const listCaseWorkRecords = (caseId: string) =>
  requestClient.post<CaseWorkRecordList>('/case/work-record/list', { id: caseId });

export function saveCaseWorkRecord(data: SaveCaseWorkRecordRequest, files: File[]) {
  const form = new FormData();
  form.append('data', new Blob([JSON.stringify(data)], { type: 'application/json' }));
  files.forEach((file) => form.append('files', file));
  return requestClient.post<CaseWorkRecord>('/case/work-record/save', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });
}

export const deleteCaseWorkRecord = (id: string, revision: number) =>
  requestClient.post<void>('/case/work-record/delete', { id, revision });
