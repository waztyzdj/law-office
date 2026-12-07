<script setup lang="ts">
import type { CaseLetterContent } from '#/api/case/application';

import { computed, ref } from 'vue';
import { AutoComplete, DatePicker, Form, FormItem, Input, InputNumber, Modal, Radio, message } from 'ant-design-vue';

import { cleanLetterContent, getLetterFields, isCustomLetterType, letterStageOptions, validateLetterContent } from '../letter';

const emit = defineEmits<{ saved: [content: CaseLetterContent]; opened: [value: boolean] }>();
const visible = ref(false);
const letterType = ref('');
const content = ref<CaseLetterContent>({});
const fields = computed(() => getLetterFields(letterType.value));
const getPopupContainer = (trigger: HTMLElement) => trigger.parentElement ?? trigger;

function open(type: string, value: CaseLetterContent) {
  letterType.value = type;
  content.value = { ...value };
  visible.value = true;
  emit('opened', true);
}
function close() {
  visible.value = false;
  emit('opened', false);
}
function handleSave() {
  const error = validateLetterContent(letterType.value, content.value);
  if (error) { message.warning(error); return; }
  emit('saved', cleanLetterContent(letterType.value, content.value));
  close();
}
defineExpose({ open });
</script>

<template>
  <Modal :open="visible" title="添加函件内容" :width="720" :z-index="1200" ok-text="确定" cancel-text="取消" :mask-closable="false" @ok="handleSave" @cancel="close">
    <Form label-align="left" label-wrap class="content-form">
      <FormItem label="函件类型"><span class="long-text">{{ letterType }}</span></FormItem>
      <FormItem v-for="item in fields" :key="item.key" :label="item.label" :required="item.required">
        <DatePicker
          v-if="item.type === 'date'" v-model:value="content[item.key]" format="YYYY-MM-DD" value-format="YYYY-MM-DD"
          :get-popup-container="getPopupContainer" :popup-style="{ zIndex: 1210 }" :placeholder="`请选择${item.label}`" class="full-width"
        />
        <Radio.Group v-else-if="item.type === 'stage'" v-model:value="content[item.key]" class="stage-options" :options="letterStageOptions" />
        <InputNumber v-else-if="item.type === 'number'" :value="content[item.key] ? Number(content[item.key]) : undefined" :min="1" :max="9999999999" :precision="0" :controls="false" :placeholder="`请输入${item.label}`" class="full-width" @update:value="(value) => content[item.key] = value == null ? undefined : String(value)" />
        <AutoComplete v-else-if="item.type === 'agency'" v-model:value="content[item.key]" :options="[]" :maxlength="item.maxLength" :placeholder="item.placeholder" class="full-width" />
        <Input.TextArea v-else-if="item.type === 'textarea'" v-model:value="content[item.key]" :rows="6" :maxlength="item.maxLength" show-count class="textarea-count" :placeholder="`请输入${item.label}`" />
        <Input v-else v-model:value="content[item.key]" :maxlength="item.maxLength" :placeholder="item.placeholder ?? `请输入${item.label}`" />
      </FormItem>
      <div v-if="!isCustomLetterType(letterType)" class="content-notice">如上述内容有无法确定的，请选择“其他”函件类型填写。</div>
    </Form>
  </Modal>
</template>

<style scoped>
.content-form { box-sizing: border-box; width: 100%; max-height: 65vh; margin: 0; padding: 12px 4px; overflow-y: auto; }
.content-form :deep(.ant-form-item-label) { flex: 0 0 112px; max-width: 112px; }
.content-form :deep(.ant-form-item-control) { flex: 1 1 0; min-width: 0; }
.content-form :deep(.ant-form-item-label > label) { height: auto; min-height: 32px; }
.full-width { width: 100%; }
.long-text { overflow-wrap: anywhere; }
.stage-options { display: flex; flex-wrap: wrap; gap: 10px 0; }
.content-notice { margin-top: 20px; color: hsl(var(--destructive)); text-align: center; }
.textarea-count { display: flow-root; }
@media (max-width: 639px) {
  .content-form :deep(.ant-form-item-label) { flex: 0 0 96px; max-width: 96px; text-align: left; }
}
</style>
