<script setup lang="ts">
import type { Cause, CauseCategory } from '#/api/case/management';

import { computed, ref } from 'vue';

import { useAccess } from '@vben/access';
import { PlusOutlined, SearchOutlined } from '@ant-design/icons-vue';
import {
  Alert,
  Button,
  Card,
  Empty,
  Input,
  Modal,
  Select,
  TabPane,
  Tabs,
  message,
} from 'ant-design-vue';

import { permissionCodes } from '#/constants/permissions';
import { useCaseCatalog } from '../hooks/useCaseCatalog';
import { categories, options } from '../management/constants';
import CaseCatalogFormDrawer from './CaseCatalogFormDrawer.vue';
import CaseCatalogTable from './CaseCatalogTable.vue';

const props = defineProps<{ kind: 'cause' | 'project-type' }>();
const { hasAccessByCodes } = useAccess();
const isProject = computed(() => props.kind === 'project-type');
const label = computed(() => (isProject.value ? '项目类型' : '案由'));
const permissions = computed(() =>
  isProject.value ? permissionCodes.caseProjectType : permissionCodes.caseCause,
);
const canEdit = computed(() => hasAccessByCodes([permissions.value.edit]));
const canView = computed(
  () => canEdit.value || hasAccessByCodes([permissions.value.view]),
);
const causeOptions = options(categories).filter(
  ({ value }) => value !== 'non_litigation_project',
);
const causeCategory =
  ref<Exclude<CauseCategory, 'non_litigation_project'>>('civil');
const category = computed(() =>
  isProject.value ? 'non_litigation_project' : causeCategory.value,
);
const editor = ref<InstanceType<typeof CaseCatalogFormDrawer>>();
const {
  branchKeys,
  clearFilters,
  deleting,
  expandedKeys,
  failed,
  filtering,
  keyword,
  load,
  loading,
  parentOptions,
  remove,
  results,
  status,
  total,
} = useCaseCatalog(category, canView);
const busy = computed(() => loading.value || deleting.value);
const allExpanded = computed(
  () =>
    branchKeys.value.length > 0 &&
    branchKeys.value.every((key) => expandedSet.value.has(key)),
);
const expandedSet = computed(() => new Set(expandedKeys.value));

function handleDelete(record: Cause) {
  if (!canEdit.value || busy.value) return;
  Modal.confirm({
    title: `删除${label}`,
    content: `确认删除“${record.causeName}”？`,
    okText: '删除',
    okType: 'danger',
    cancelText: '取消',
    onOk: async () => {
      if (!canEdit.value) return;
      await remove(record.id);
      message.success('删除成功');
    },
  });
}
</script>

<template>
  <main class="catalog-page">
    <Card>
      <header class="catalog-header">
        <h1>{{ label }}管理</h1>
        <Button
          v-if="canEdit"
          type="primary"
          :disabled="busy || failed"
          @click="editor?.open()"
        >
          <template #icon><PlusOutlined /></template>新增{{ label }}
        </Button>
      </header>
      <Empty v-if="!canView" :description="`当前账号没有${label}访问权限`" />
      <template v-else>
        <Tabs
          v-if="!isProject"
          v-model:active-key="causeCategory"
          aria-label="案由分类"
        >
          <TabPane
            v-for="item in causeOptions"
            :key="item.value"
            :tab="item.label"
            :disabled="deleting"
          />
        </Tabs>
        <div class="catalog-toolbar">
          <div class="catalog-filters">
            <Input
              v-model:value="keyword"
              allow-clear
              placeholder="搜索名称或编码"
              aria-label="搜索名称或编码"
            >
              <template #prefix
                ><SearchOutlined class="text-muted-foreground"
              /></template>
            </Input>
            <Select
              v-model:value="status"
              allow-clear
              placeholder="全部状态"
              aria-label="筛选状态"
              :options="[
                { label: '启用', value: 'enabled' },
                { label: '停用', value: 'disabled' },
              ]"
            />
          </div>
          <div v-if="!failed && !loading" class="catalog-summary">
            <span aria-live="polite">{{
              filtering ? `匹配 ${results.count} 项` : `共 ${total} 项`
            }}</span>
            <Button
              v-if="branchKeys.length"
              size="small"
              type="link"
              @click="expandedKeys = allExpanded ? [] : [...branchKeys]"
            >
              {{ allExpanded ? '收起全部' : '展开全部' }}
            </Button>
          </div>
        </div>
        <Alert
          v-if="failed"
          type="error"
          show-icon
          :message="`${label}加载失败`"
        >
          <template #action
            ><Button size="small" @click="load()">重试</Button></template
          >
        </Alert>
        <CaseCatalogTable
          v-else
          v-model:expanded-keys="expandedKeys"
          :kind="kind"
          :rows="results.tree"
          :busy="busy"
          :can-edit="canEdit"
          :filtering="filtering"
          :label="label"
          @add-child="(record) => editor?.open(undefined, record.id)"
          @edit="(record) => editor?.open(record)"
          @delete="handleDelete"
          @clear="clearFilters"
        />
        <CaseCatalogFormDrawer
          v-if="canEdit"
          :key="category"
          ref="editor"
          :category="category"
          :label="label"
          :tree-options="parentOptions"
          @saved="load"
        />
      </template>
    </Card>
  </main>
</template>

<style scoped>
.catalog-page {
  min-width: 0;
  padding: 16px;
}
.catalog-header,
.catalog-toolbar,
.catalog-filters,
.catalog-summary {
  display: flex;
  align-items: center;
  gap: 12px;
}
.catalog-header,
.catalog-toolbar {
  justify-content: space-between;
  flex-wrap: wrap;
}
.catalog-header {
  margin-bottom: 16px;
}
.catalog-header h1 {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
}
.catalog-toolbar {
  margin-bottom: 16px;
}
.catalog-filters {
  flex: 1;
}
.catalog-filters .ant-input-affix-wrapper {
  width: min(320px, 100%);
}
.catalog-filters .ant-select {
  min-width: 104px;
}
.catalog-summary {
  gap: 6px;
  color: hsl(var(--muted-foreground));
  font-size: 13px;
}
@media (max-width: 640px) {
  .catalog-page {
    padding: 8px;
  }
  .catalog-page :deep(.ant-card-body) {
    padding: 16px 12px;
  }
  .catalog-filters {
    flex-basis: 100%;
    min-width: 0;
    gap: 8px;
  }
  .catalog-filters .ant-input-affix-wrapper {
    flex: 1;
    min-width: 0;
  }
}
</style>
