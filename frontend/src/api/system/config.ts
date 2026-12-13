import type { BasePageReq } from '#/framework/api/base.api';

import { BaseApi } from '#/framework/api/base.api';

export interface SysConfigInfo {
  id?: string;
  configCode: string;
  configName: string;
  configValue: string;
  createTime?: string;
  updateTime?: string;
}

const configApi = new BaseApi('/config');

export const pageConfigs = (params: BasePageReq) => configApi.page<SysConfigInfo>(params);
export const saveConfig = (data: SysConfigInfo) => configApi.save<SysConfigInfo>(data);
export const deleteConfig = (id: string | number) => configApi.delete({ id: String(id) });
