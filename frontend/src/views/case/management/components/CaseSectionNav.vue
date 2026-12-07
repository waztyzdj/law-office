<script setup lang="ts">
import { Menu } from 'ant-design-vue';

export interface CaseSectionNavItem {
  key: string;
  label: string;
  count?: number;
  children?: CaseSectionNavItem[];
}

interface CaseSectionMenuItem {
  key: string;
  label: string;
}

defineProps<{
  items: CaseSectionNavItem[];
  activeKey: string;
}>();
const emit = defineEmits<{ select: [key: string] }>();

function mapMenuItems(items: CaseSectionNavItem[]): CaseSectionMenuItem[] {
  return items.flatMap((item) => {
    const label = item.count == null || item.count === 0 ? item.label : `${item.label} (${item.count})`;
    if (!item.children?.length) {
      return [{ key: item.key, label }];
    }
    return mapMenuItems(item.children);
  });
}
</script>

<template>
  <nav class="section-nav" aria-label="当前信息区导航">
    <Menu
      :selected-keys="[activeKey]"
      mode="inline"
      :items="mapMenuItems(items)"
      @click="({ key }) => emit('select', String(key))"
    />
  </nav>
</template>

<style scoped>
.section-nav {
  align-self: start;
  min-width: 0;
  max-height: 100%;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 4px;
  border: 1px solid hsl(var(--border));
  border-radius: 8px;
  background: hsl(var(--background));
}
.section-nav :deep(.ant-menu) {
  border-inline-end: 0;
  background: transparent;
}
.section-nav :deep(.ant-menu-item) {
  margin: 2px 0;
  width: 100%;
  height: auto;
  min-height: 40px;
  padding: 9px 8px !important;
  line-height: 1.4;
  white-space: normal;
}
.section-nav :deep(.ant-menu-title-content) {
  min-width: 0;
  white-space: normal;
  overflow-wrap: anywhere;
}
.section-nav :deep(.ant-menu-item-selected),
.section-nav :deep(.ant-menu-submenu-selected > .ant-menu-submenu-title) {
  color: hsl(var(--primary));
}
.section-nav :deep(.ant-menu-item-selected) {
  background: hsl(var(--primary) / 0.1);
}
@media (max-width: 720px) {
  .section-nav {
    padding: 4px;
  }
  .section-nav :deep(.ant-menu-item) {
    font-size: 12px;
  }
}
</style>
