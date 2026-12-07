<script setup lang="ts">
import type {
  CasePage,
  CaseQuery,
  CaseRecord,
  CaseStageCode,
  CaseType,
} from '#/api/case/management';
import { computed, ref, watch } from 'vue';
import {
  Alert,
  Button,
  Dropdown,
  Empty,
  InputSearch,
  Menu,
  MenuItem,
  Pagination,
  RadioButton,
  RadioGroup,
  Select,
  Spin,
  TabPane,
  Tabs,
} from 'ant-design-vue';
import {
  DownOutlined,
  FilterOutlined,
  PlusOutlined,
} from '@ant-design/icons-vue';
import { caseTypes, options } from '../constants';
import CaseAdvancedFilter from './CaseAdvancedFilter.vue';
import CaseListItem from './CaseListItem.vue';

const props = defineProps<{
  query: CaseQuery;
  page: CasePage;
  loading: boolean;
  error: boolean;
  canCreate: boolean;
}>();
const emit = defineEmits<{
  filter: [Partial<CaseQuery>];
  paginate: [number, number];
  open: [CaseRecord];
  create: [CaseType];
  retry: [];
}>();
const search = ref('');
const advanced = ref(false);
watch(() => props.query.keyword, (keyword) => { search.value = keyword || ''; }, { immediate: true });
const sorts: Array<{ value: CaseQuery['sortBy']; label: string }> = [
  { value: 'updated', label: '更新时间' }, { value: 'created', label: '创建时间' },
  { value: 'receivable', label: '累计应收' }, { value: 'received', label: '累计已收' },
];
const scopes: { key: CaseQuery['scope']; label: string }[] = [
  { key: 'all', label: '全部' },
  { key: 'mine', label: '我的案件' },
  { key: 'lead_lawyer', label: '主办' },
  { key: 'co_lawyer', label: '协办' },
  { key: 'legal_assistant', label: '助理' },
  { key: 'business_manager', label: '业务员' },
  { key: 'public', label: '公共案源' },
  { key: 'history', label: '历史案件' },
];
const count = computed(() =>
  Object.values(props.page.typeCounts).reduce((sum, n) => sum + n, 0),
);
const types = options(caseTypes);
const stageOptions: Array<{ value: CaseStageCode; label: string }> = [
  { value: 'intake', label: '成案审核' },
  { value: 'contract', label: '合同审核' },
  { value: 'closing', label: '结案审核' },
  { value: 'archive', label: '卷宗归档' },
];
const selectedStage = computed(() => props.query.currentStage ?? '__all__');
function handleStage(value: unknown) {
  emit('filter', { currentStage: typeof value === 'string' && stageOptions.some((item) => item.value === value)
    ? value as CaseStageCode : undefined });
}
function sort(by: CaseQuery['sortBy']) {
  emit('filter', {
    sortBy: by,
    ascending: props.query.sortBy === by ? !props.query.ascending : false,
  });
}
</script>
<template>
  <section class="case-list bg-background">
    <div class="tools">
      <RadioGroup class="scope-control" :value="query.scope" aria-label="案件范围筛选">
        <RadioButton v-for="scope in scopes" :key="scope.key" :value="scope.key"
          @click="emit('filter', { scope: scope.key })">{{ scope.label }}</RadioButton>
      </RadioGroup>
      <RadioGroup :value="query.sortBy" aria-label="案件排序">
        <RadioButton
          v-for="item in sorts"
          :key="item.value"
          :value="item.value"
          @click="sort(item.value)"
        >
          {{ item.label }}
          {{ query.sortBy === item.value ? (query.ascending ? '↑' : '↓') : '↕' }}
        </RadioButton>
      </RadioGroup>
      <Select class="stage-filter" :value="selectedStage" :options="[{ value: '__all__', label: '全部阶段' }, ...stageOptions]"
        aria-label="案件阶段快捷筛选" @update:value="handleStage" />
      <InputSearch
        v-model:value="search"
        class="search"
        allow-clear
        placeholder="搜索案件名称、流水号、编号或委托人"
        @search="(keyword) => emit('filter', { keyword: keyword.trim() })"
      />
      <Button
        type="text"
        :aria-expanded="advanced"
        @click="advanced = !advanced"
      >
        <FilterOutlined /> {{ advanced ? '收起筛选' : '高级筛选' }}</Button
      >
    </div>
    <CaseAdvancedFilter :query="query" :open="advanced" :loading="loading" @apply="emit('filter', $event)" />
    <div v-if="canCreate" class="actions">
      <Dropdown :trigger="['click']">
        <Button type="primary">
          <PlusOutlined /> 添加案件 <DownOutlined />
        </Button>
        <template #overlay>
          <Menu @click="({ key }) => emit('create', key as CaseType)">
            <MenuItem v-for="type in types" :key="type.value">{{
              type.label
            }}</MenuItem>
          </Menu>
        </template>
      </Dropdown>
    </div>
    <div class="body">
      <Tabs
        size="small"
        :active-key="query.caseType || 'all'"
        @change="
          (key) =>
            emit('filter', {
              caseType: key === 'all' ? undefined : (key as CaseType),
            })
        "
      >
        <TabPane key="all" :tab="`全部案件 (${count})`" />
        <TabPane
          v-for="type in types"
          :key="type.value"
          :tab="`${type.label} (${page.typeCounts[type.value] || 0})`"
        />
      </Tabs>
      <Spin :spinning="loading">
        <Alert v-if="error" type="error" message="案件列表加载失败" show-icon>
          <template #action>
            <Button size="small" @click="emit('retry')">重试</Button>
          </template>
        </Alert>
        <Empty
          v-else-if="!page.records.length"
          class="empty"
          :description="loading ? '正在加载案件' : '没有符合条件的案件'"
        />
        <CaseListItem
          v-for="row in error ? [] : page.records"
          :key="row.id"
          :record="row"
          @open="emit('open', $event)"
        />
      </Spin>
      <Pagination
        v-if="!error && page.total"
        class="paging"
        :current="query.pageNum"
        :page-size="query.pageSize"
        :total="page.total"
        show-size-changer
        :show-total="(total) => '共 ' + total + ' 件'"
        @change="(p, s) => emit('paginate', p, s)"
      />
    </div>
  </section>
</template>
<style scoped>
.case-list {
  border-radius: 8px;
  min-width: 0;
  color: var(--ant-color-text);
}
.tools,
.actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.tools,
.actions {
  padding: 14px 20px;
  border-bottom: 1px solid var(--ant-color-border-secondary, #edf0f4);
}
.tools { flex-wrap: wrap; }
.tools :deep(.ant-radio-group) { flex: none; }
.tools .scope-control { max-width: 100%; overflow-x: auto; overflow-y: hidden; }
.tools .stage-filter { flex: none; }
.tools :deep(.ant-radio-button-wrapper) { white-space: nowrap; }
.search {
  flex: 1;
  min-width: 140px;
  max-width: 620px;
}
.tools :deep(.ant-btn-text) { flex: none; white-space: nowrap; }
.stage-filter { min-width: 150px; }
.actions {
  justify-content: flex-end;
  min-height: 48px;
}
.actions:empty {
  display: none;
}
.body {
  padding: 8px 20px 20px;
}
.body :deep(.ant-tabs-nav) {
  margin-bottom: 0;
}
.paging {
  text-align: right;
  margin-top: 18px;
}
.empty {
  padding: 36px 0;
}
@media (max-width: 700px) {
  .body,
  .tools,
  .actions {
    padding-left: 12px;
    padding-right: 12px;
  }
  .search {
    min-width: 140px;
    max-width: none;
  }
}
</style>
