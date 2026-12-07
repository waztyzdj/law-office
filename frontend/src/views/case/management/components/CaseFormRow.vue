<script setup lang="ts">
import { useId } from 'vue';

withDefaults(defineProps<{ label: string; required?: boolean }>(), {
  required: false,
});
const labelId = useId();
</script>

<template>
  <div class="case-row" role="group" :aria-labelledby="labelId">
    <span :id="labelId" class="case-row-label">
      <span v-if="required" class="required-mark">*</span>{{ label }}：
    </span>
    <div class="min-w-0"><slot /></div>
  </div>
</template>

<style scoped>
.case-row {
  display: grid;
  grid-template-columns: 7rem minmax(0, 1fr);
  gap: 0.5rem;
}
.case-row-label {
  padding-top: 4px;
  line-height: 24px;
  text-align: right;
}
.required-mark {
  color: var(--ant-color-error, #ff4d4f);
  margin-right: 4px;
}
@media (max-width: 639px) {
  .case-row {
    grid-template-columns: minmax(0, 1fr);
    gap: 4px;
  }
  .case-row-label {
    padding-top: 0;
    text-align: left;
  }
}
</style>
