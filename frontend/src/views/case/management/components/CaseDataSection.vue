<script setup lang="ts">
import { Empty } from 'ant-design-vue';

withDefaults(
  defineProps<{
    id: string;
    title: string;
    description?: string;
    empty?: string;
  }>(),
  { description: '', empty: '暂无数据' },
);
</script>

<template>
  <section :id="id" class="data-section" :aria-labelledby="`${id}-title`">
    <div class="section-heading">
      <div>
        <h2 :id="`${id}-title`">{{ title }}</h2>
        <p v-if="description">{{ description }}</p>
      </div>
      <slot name="actions" />
    </div>
    <div v-if="$slots.default" class="section-content">
      <slot />
    </div>
    <Empty v-else :image="Empty.PRESENTED_IMAGE_SIMPLE" :description="empty" />
  </section>
</template>

<style scoped>
.data-section {
  scroll-margin-top: 18px;
  padding: 18px 20px;
  border: 1px solid hsl(var(--border));
  border-radius: 8px;
  background: hsl(var(--background));
}
.section-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 12px;
  border-bottom: 1px solid hsl(var(--border));
}
.section-heading h2 {
  margin: 0;
  color: hsl(var(--primary));
  font-size: 16px;
  font-weight: 650;
}
.section-heading p {
  margin: 4px 0 0;
  color: hsl(var(--muted-foreground));
  font-size: 13px;
}
.section-content {
  padding-top: 16px;
}
.data-section :deep(.ant-empty) {
  margin: 24px 0 8px;
}
</style>
