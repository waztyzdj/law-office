<script setup lang="ts">
import type { Cause } from '#/api/case/management';
import type { CatalogNode } from '../hooks/useCaseCatalog';

import { computed } from 'vue';

import {
  EllipsisOutlined,
  FileTextOutlined,
  FolderOpenOutlined,
  FolderOutlined,
} from '@ant-design/icons-vue';
import { useMediaQuery } from '@vueuse/core';
import {
  Badge,
  Button,
  Dropdown,
  Empty,
  Menu,
  MenuItem,
  Tooltip,
} from 'ant-design-vue';

import { BaseTable } from '#/components/BaseTable';
import { defineTableColumns } from '#/composables/Table';

const props = defineProps<{
  kind: 'cause' | 'project-type';
  label: string;
  rows: CatalogNode[];
  canEdit: boolean;
  busy: boolean;
  filtering: boolean;
}>();
const emit = defineEmits<{
  addChild: [record: Cause];
  edit: [record: Cause];
  delete: [record: Cause];
  clear: [];
}>();
const expandedKeys = defineModel<string[]>('expandedKeys', { required: true });
const compact = useMediaQuery('(max-width: 767px)');
const table = computed(() =>
  defineTableColumns<Cause>(
    [
      { dataIndex: 'causeName', title: `${props.label}名称` },
      ...(compact.value
        ? []
        : [
            { dataIndex: 'causeCode', title: '编码', options: { width: 168 } },
            {
              dataIndex: 'sortOrder',
              title: '排序',
              options: { width: 80, columnType: 'number' as const },
            },
          ]),
      {
        dataIndex: 'status',
        title: '状态',
        options: { width: compact.value ? 66 : 96, align: 'center' },
      },
      ...(props.canEdit
        ? [
            {
              dataIndex: 'action',
              title: '操作',
              options: {
                width: compact.value ? 56 : 180,
                fixed: 'right' as const,
                hasFilter: false,
              },
            },
          ]
        : []),
    ],
    undefined,
    undefined,
    undefined,
    { tableKey: `case_${props.kind}_catalog` },
  ),
);
</script>

<template>
  <BaseTable
    :columns="table.columns"
    :data-source="rows"
    :loading="busy"
    :show-card="false"
    :show-toolbar="false"
    :bordered="false"
    :pagination="false"
    size="middle"
    row-key="id"
    :indent-size="compact ? 10 : 20"
    :expanded-row-keys="expandedKeys"
    :scroll="{
      x: compact ? 292 : 760,
      y: 'clamp(240px, calc(100dvh - 318px), 840px)',
    }"
    @expanded-rows-change="(keys) => (expandedKeys = keys.map(String))"
  >
    <template #bodyCell="{ column, record }">
      <div v-if="column.key === 'causeName'" class="catalog-name-cell">
        <Tooltip :title="record.causeName">
          <span
            class="catalog-name"
            :class="{ 'catalog-branch': record.childCount }"
          >
            <component
              v-if="record.childCount"
              :is="
                expandedKeys.includes(record.id)
                  ? FolderOpenOutlined
                  : FolderOutlined
              "
              aria-hidden="true"
              class="catalog-node-icon text-primary"
            />
            <FileTextOutlined
              v-else
              aria-hidden="true"
              class="catalog-node-icon text-muted-foreground"
            />
            {{ record.causeName }}
          </span>
        </Tooltip>
        <span v-if="compact" class="catalog-code">{{ record.causeCode }}</span>
      </div>
      <Badge
        v-else-if="column.key === 'status'"
        :status="record.status === 'enabled' ? 'success' : 'default'"
        :text="record.status === 'enabled' ? '启用' : '停用'"
      />
      <template v-else-if="column.key === 'action'">
        <div v-if="!compact" class="catalog-actions">
          <Button
            size="small"
            type="link"
            :disabled="busy"
            @click="emit('addChild', record)"
            >新增下级</Button
          >
          <Button
            size="small"
            type="link"
            :disabled="busy"
            @click="emit('edit', record)"
            >编辑</Button
          >
          <Button
            size="small"
            type="link"
            danger
            :disabled="busy || !!record.childCount"
            :title="record.childCount ? '请先移除下级条目' : undefined"
            @click="emit('delete', record)"
            >删除</Button
          >
        </div>
        <Dropdown v-else :trigger="['click']">
          <Button
            size="small"
            type="text"
            :aria-label="`操作：${record.causeName}`"
            :disabled="busy"
            ><EllipsisOutlined
          /></Button>
          <template #overlay>
            <Menu>
              <MenuItem key="child" @click="emit('addChild', record)"
                >新增下级</MenuItem
              >
              <MenuItem key="edit" @click="emit('edit', record)">编辑</MenuItem>
              <MenuItem
                key="delete"
                danger
                :disabled="!!record.childCount"
                @click="emit('delete', record)"
                >删除</MenuItem
              >
            </Menu>
          </template>
        </Dropdown>
      </template>
    </template>
    <template #emptyText>
      <Empty
        :image="Empty.PRESENTED_IMAGE_SIMPLE"
        :description="filtering ? '没有匹配的条目' : `暂无${label}`"
      >
        <Button v-if="filtering" type="link" @click="emit('clear')"
          >清除筛选</Button
        >
      </Empty>
    </template>
  </BaseTable>
</template>

<style scoped>
.catalog-name-cell {
  overflow: hidden;
}
.catalog-name {
  white-space: normal;
  overflow-wrap: anywhere;
}
.catalog-branch {
  font-weight: 500;
}
.catalog-node-icon {
  margin-right: 5px;
}
.catalog-code {
  display: block;
  overflow: hidden;
  font-size: 12px;
  color: hsl(var(--muted-foreground));
  text-overflow: ellipsis;
}
.catalog-actions {
  display: flex;
  justify-content: center;
  gap: 2px;
}
.catalog-actions .ant-btn {
  padding-inline: 4px;
}
@media (max-width: 767px) {
  :deep(.ant-table-cell) {
    padding-inline: 6px !important;
  }
  :deep(.ant-badge-status-text) {
    margin-inline-start: 4px;
    font-size: 12px;
  }
}
</style>
