import type { SysConfigInfo } from '#/api/system/config';

import { deleteConfig, pageConfigs } from '#/api/system/config';
import { useTable } from '#/composables/Table';

export function useConfigTable() {
  const table = useTable({
    apiConfig: { fetchData: pageConfigs, deleteItem: deleteConfig },
    storageConfig: { filtersKey: 'config_list_filters' },
    deleteConfig: {
      title: '确认删除',
      content: (record: SysConfigInfo) => `确认删除配置项“${record.configName}”吗？`,
    },
  });

  async function loadData() {
    await table.loadData();
  }

  return { ...table, loadData };
}
