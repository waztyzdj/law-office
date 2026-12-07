<script setup lang="ts">
import type { CaseContractApplicationAddress } from '#/api/case/contract';

import { reactive, ref } from 'vue';
import { useVbenDrawer } from '@vben/common-ui';
import { Form, FormItem, Input, Radio, message } from 'ant-design-vue';

import { saveCaseLetterAddress } from '#/api/case/application';

const emit = defineEmits<{ saved: [address: CaseContractApplicationAddress]; opened: [value: boolean]; busy: [value: boolean] }>();
const caseId = ref('');
const saving = ref(false);
const draft = reactive<CaseContractApplicationAddress>(emptyAddress());
const [Drawer, drawer] = useVbenDrawer({
  title: '添加信息', zIndex: 1200, class: 'w-full md:w-[50vw]! md:max-w-none!', confirmText: '保存',
  closeOnClickModal: true, onConfirm: handleSave,
  onOpenChange: (value) => emit('opened', value),
});
function emptyAddress(): CaseContractApplicationAddress {
  return { recipientName: '', recipientPhone: '', province: '', city: '', district: '', detailAddress: '', postalCode: '', defaultFlag: false };
}
function open(id: string) {
  if (saving.value) return;
  caseId.value = id;
  Object.assign(draft, emptyAddress());
  drawer.open();
}
async function handleSave() {
  if (saving.value) return;
  const phone = draft.recipientPhone.trim();
  if (!draft.recipientName.trim() || !/^1\d{10}$/.test(phone) || !draft.province.trim() || !draft.city.trim() || !draft.district.trim() || !draft.detailAddress.trim()) {
    message.warning('请完整填写收件人、手机号、省市区和详细地址'); return;
  }
  saving.value = true;
  drawer.lock();
  emit('busy', true);
  try {
    const address = await saveCaseLetterAddress({ ...draft, caseId: caseId.value,
      recipientName: draft.recipientName.trim(), recipientPhone: phone, province: draft.province.trim(),
      city: draft.city.trim(), district: draft.district.trim(), detailAddress: draft.detailAddress.trim(), postalCode: draft.postalCode?.trim() || undefined });
    emit('saved', address);
    await drawer.close();
  } catch { message.error('收件地址保存失败，请重试'); }
  finally { drawer.unlock(); saving.value = false; emit('busy', false); }
}
defineExpose({ open });
</script>

<template>
  <Drawer>
    <Form :label-col="{ xs: 24, sm: 6 }" :wrapper-col="{ xs: 24, sm: 18 }" :disabled="saving" class="address-form">
      <FormItem label="默认地址"><Radio.Group v-model:value="draft.defaultFlag"><Radio :value="false">否</Radio><Radio :value="true">是</Radio></Radio.Group></FormItem>
      <FormItem label="收件人" required><Input v-model:value="draft.recipientName" :maxlength="100" placeholder="请输入" /></FormItem>
      <FormItem label="手机号" required><Input v-model:value="draft.recipientPhone" :maxlength="11" placeholder="请输入" /></FormItem>
      <FormItem label="省/市/区" required><div class="region-inputs"><Input v-model:value="draft.province" :maxlength="64" placeholder="省份" /><Input v-model:value="draft.city" :maxlength="64" placeholder="城市" /><Input v-model:value="draft.district" :maxlength="64" placeholder="区县" /></div></FormItem>
      <FormItem label="详细地址" required><Input v-model:value="draft.detailAddress" :maxlength="255" placeholder="请输入" /></FormItem>
      <FormItem label="邮政编码"><Input v-model:value="draft.postalCode" :maxlength="20" placeholder="请输入" /></FormItem>
    </Form>
  </Drawer>
</template>

<style scoped>
.address-form { width: 100%; max-width: 660px; margin: 0 auto; padding: 16px 4px; }
.region-inputs { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; width: 100%; }
@media (max-width: 600px) { .region-inputs { grid-template-columns: 1fr; } }
</style>
