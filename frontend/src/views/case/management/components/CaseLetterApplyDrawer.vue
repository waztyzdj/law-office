<script setup lang="ts">
import type { CaseLetterApplyItem, CaseLetterContent, CaseLetterOptions } from '#/api/case/application';
import type { CaseContractApplicationAddress } from '#/api/case/contract';
import type { DictOption } from '#/api/system/dict';

import { onBeforeUnmount, ref } from 'vue';
import { useVbenDrawer } from '@vben/common-ui';
import { Alert, Button, Form, FormItem, Input, InputNumber, Modal, Radio, Select, Spin, message } from 'ant-design-vue';
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons-vue';

import { applyCaseLetters, getCaseLetterOptions } from '#/api/case/application';
import { listDictOptionsByCode } from '#/api/system/dict';

import { cleanLetterContent, createLetterContent, isCustomLetterType, summarizeLetterContent, validateLetterContent } from '../letter';
import CaseLetterAddressDrawer from './CaseLetterAddressDrawer.vue';
import CaseLetterContentModal from './CaseLetterContentModal.vue';

interface LetterDraft extends Omit<CaseLetterApplyItem, 'copies'> {
  key: number;
  copies: number | undefined;
  contentSaved: boolean;
  selectedAddressId?: string;
}

const emit = defineEmits<{ saved: []; busy: [value: boolean] }>();
const options = ref<CaseLetterOptions>();
const typeOptions = ref<DictOption[]>([]);
const addresses = ref<CaseContractApplicationAddress[]>([]);
const letters = ref<LetterDraft[]>([]);
const loading = ref(false);
const submitting = ref(false);
const savingAddress = ref(false);
const failed = ref(false);
const contentOpened = ref(false);
const addressOpened = ref(false);
const activeContentKey = ref<number>();
const activeAddressKey = ref<number>();
const caseId = ref('');
const contentModal = ref<InstanceType<typeof CaseLetterContentModal>>();
const addressDrawer = ref<InstanceType<typeof CaseLetterAddressDrawer>>();
let invocation = 0;
let nextKey = 0;

const [Drawer, drawer] = useVbenDrawer({
  title: '申请函件', zIndex: 1100, class: 'w-full md:w-[50vw]! md:max-w-none!',
  closeOnClickModal: true, showConfirmButton: false,
  onBeforeClose: () => !contentOpened.value && !addressOpened.value,
  onOpenChange: (open) => { if (!open) invocation++; },
});

const addressSummary = (address: CaseContractApplicationAddress) =>
  [address.province, address.city, address.district, address.detailAddress].filter(Boolean).join(' ');

function newLetter(): LetterDraft {
  return { key: ++nextKey, letterType: '', letterTitle: '', content: createLetterContent(options.value?.defaults),
    contentSaved: false, copies: 1, deliveryMethod: 'pickup', pickupLocation: '', remark: '',
    selectedAddressId: (addresses.value.find((item) => item.defaultFlag) ?? addresses.value[0])?.id };
}
function handleAdd() {
  if (submitting.value || savingAddress.value || !options.value?.canApply) return;
  if (letters.value.length >= 50) { message.warning('每次最多申请50封函件'); return; }
  letters.value.push(newLetter());
}
function handleDelete(key: number) {
  if (submitting.value || savingAddress.value || letters.value.length < 2) return;
  letters.value = letters.value.filter((item) => item.key !== key);
}
function handleTypeChange(letter: LetterDraft) {
  letter.letterTitle = '';
  letter.content = createLetterContent(options.value?.defaults);
  letter.contentSaved = false;
}
async function load() {
  const current = ++invocation;
  loading.value = true;
  failed.value = false;
  const [optionResult, typeResult] = await Promise.allSettled([
    getCaseLetterOptions(caseId.value), listDictOptionsByCode('case_letter_type'),
  ]);
  if (current !== invocation) return;
  if (optionResult.status === 'fulfilled' && typeResult.status === 'fulfilled') {
    options.value = optionResult.value;
    addresses.value = optionResult.value.addresses ?? [];
    typeOptions.value = typeResult.value;
    letters.value = [newLetter()];
  } else {
    options.value = undefined;
    failed.value = true;
  }
  loading.value = false;
}
function open(id: string) {
  if (submitting.value || savingAddress.value || contentOpened.value || addressOpened.value) return;
  caseId.value = id;
  options.value = undefined;
  typeOptions.value = [];
  addresses.value = [];
  letters.value = [];
  drawer.open();
  void load();
}
function handleContentOpen(letter: LetterDraft) {
  if (!letter.letterType || submitting.value || savingAddress.value) return;
  activeContentKey.value = letter.key;
  contentModal.value?.open(letter.letterType, letter.content);
}
function handleContentSaved(content: CaseLetterContent) {
  const letter = letters.value.find((item) => item.key === activeContentKey.value);
  if (!letter) return;
  letter.content = { ...content };
  letter.contentSaved = true;
}
function handleAddressOpen(letter: LetterDraft) {
  if (submitting.value || savingAddress.value) return;
  activeAddressKey.value = letter.key;
  addressDrawer.value?.open(caseId.value);
}
function handleAddressSaved(saved: CaseContractApplicationAddress) {
  addresses.value = [saved, ...addresses.value.filter((item) => item.id !== saved.id)
    .map((item) => saved.defaultFlag ? { ...item, defaultFlag: false } : item)];
  const letter = letters.value.find((item) => item.key === activeAddressKey.value);
  if (letter) letter.selectedAddressId = saved.id;
}
function handleAddressBusy(value: boolean) {
  savingAddress.value = value;
  if (value) drawer.lock(); else drawer.unlock();
  emit('busy', value);
}
function validateLetter(letter: LetterDraft): string | undefined {
  if (!letter.letterType || !typeOptions.value.some((item) => item.value === letter.letterType)) return '请选择函件类型';
  if (isCustomLetterType(letter.letterType) && !letter.letterTitle?.trim()) return '请填写函件名称';
  if (!letter.contentSaved) return '请添加函件内容';
  const error = validateLetterContent(letter.letterType, letter.content);
  if (error) return error;
  if (!Number.isInteger(letter.copies) || Number(letter.copies) < 1 || Number(letter.copies) > 9999) return '函件份数须为1至9999的整数';
  if (letter.deliveryMethod === 'pickup' && !letter.pickupLocation?.trim()) return '请填写取件地点';
  if (letter.deliveryMethod === 'express') {
    const address = addresses.value.find((item) => item.id === letter.selectedAddressId);
    if (!address) return '请选择或添加收件地址';
    if (addressSummary(address).length > 500) return '收件地址（含省市区）不能超过500字，请使用较短的新地址';
  }
  return undefined;
}
async function handleSubmit() {
  if (loading.value || submitting.value || savingAddress.value || contentOpened.value || addressOpened.value || !options.value?.canApply || !letters.value.length) return;
  for (const [index, letter] of letters.value.entries()) {
    const error = validateLetter(letter);
    if (error) { message.warning(`函件${index + 1}：${error}`); return; }
  }
  submitting.value = true;
  drawer.lock();
  emit('busy', true);
  try {
    const confirmed = await new Promise<boolean>((resolve) => {
      Modal.confirm({
        title: '确认提交',
        content: '确认提交函件申请并发送给风控主管审核吗？',
        okText: '确认提交',
        cancelText: '取消',
        zIndex: 1200,
        onOk: () => resolve(true),
        onCancel: () => resolve(false),
      });
    });
    if (!confirmed) return;
    await applyCaseLetters({ caseId: options.value.caseId, revision: options.value.revision,
      letters: letters.value.map((letter): CaseLetterApplyItem => {
        const address = addresses.value.find((item) => item.id === letter.selectedAddressId);
        const express = letter.deliveryMethod === 'express';
        return { letterType: letter.letterType, letterTitle: isCustomLetterType(letter.letterType) ? letter.letterTitle?.trim() : undefined,
          content: cleanLetterContent(letter.letterType, letter.content), copies: Number(letter.copies),
          remark: letter.remark?.trim() || undefined, deliveryMethod: letter.deliveryMethod,
          pickupLocation: !express ? letter.pickupLocation?.trim() : undefined,
          deliveryRecipientName: express ? address?.recipientName : undefined,
          deliveryRecipientPhone: express ? address?.recipientPhone : undefined,
          deliveryRecipientAddress: express && address ? addressSummary(address) : undefined };
      }) });
    await drawer.close();
    message.success('函件申请已提交风控主管审核');
    emit('saved');
  } finally {
    drawer.unlock();
    submitting.value = false;
    emit('busy', false);
  }
}
onBeforeUnmount(() => { invocation++; });
defineExpose({ open });
</script>

<template>
  <Drawer>
    <Spin v-if="loading" class="loading" />
    <Alert v-else-if="failed" type="error" show-icon message="函件申请资料加载失败">
      <template #action><Button type="link" @click="load">重试</Button></template>
    </Alert>
    <Form v-else-if="options" :label-col="{ xs: 24, sm: 6 }" :wrapper-col="{ xs: 24, sm: 18 }" class="letter-form" :disabled="submitting || savingAddress || !options.canApply">
      <Alert v-if="!options.canApply" type="warning" show-icon message="当前无权申请函件" class="mb-4" />
      <Alert v-else-if="!typeOptions.length" type="warning" show-icon message="暂无可用函件类型，请联系管理员配置" class="mb-4" />
      <h3 class="case-title">{{ options.caseTitle }}</h3>
      <section v-for="(letter, index) in letters" :key="letter.key" class="letter-card">
        <div class="card-heading"><h3>函件{{ index + 1 }}</h3><Button v-if="letters.length > 1" type="link" danger :disabled="submitting || savingAddress || !options.canApply" @click="handleDelete(letter.key)"><DeleteOutlined />删除</Button></div>
        <FormItem label="函件类型" required>
          <Select v-model:value="letter.letterType" show-search option-filter-prop="label" :options="typeOptions" :disabled="submitting || savingAddress || !options.canApply || !typeOptions.length" placeholder="请选择函件类型" @change="handleTypeChange(letter)" />
        </FormItem>
        <FormItem v-if="letter.letterType && isCustomLetterType(letter.letterType)" label="函件名称" required><Input v-model:value="letter.letterTitle" :maxlength="200" placeholder="请输入函件名称" /></FormItem>
        <FormItem label="函件内容" required>
          <div v-if="letter.contentSaved" class="content-summary">{{ summarizeLetterContent(letter.letterType, letter.content) }}</div>
          <Button type="dashed" block :disabled="submitting || savingAddress || !options.canApply || !letter.letterType" @click="handleContentOpen(letter)"><PlusOutlined v-if="!letter.contentSaved" />{{ letter.contentSaved ? '编辑函件内容' : '添加函件内容' }}</Button>
        </FormItem>
        <FormItem label="函件份数" required><InputNumber v-model:value="letter.copies" :min="1" :max="9999" :precision="0" :controls="false" placeholder="请输入函件份数（1-9999）" class="full-width" /></FormItem>
        <FormItem label="备注信息"><Input.TextArea v-model:value="letter.remark" :rows="2" :maxlength="1000" placeholder="请输入备注信息" /></FormItem>
        <FormItem label="取件方式" required><Radio.Group v-model:value="letter.deliveryMethod"><Radio value="pickup">自取</Radio><Radio value="express">快递</Radio></Radio.Group></FormItem>
        <FormItem v-if="letter.deliveryMethod === 'pickup'" label="取件地点" required><Input v-model:value="letter.pickupLocation" :maxlength="500" placeholder="请输入取件地点" /></FormItem>
        <template v-else>
          <Alert class="delivery-notice" type="warning" show-icon message="快递服务现仅支持律所邮寄给律师本人，暂不支持快递给第三方哦！" />
          <FormItem label="收件地址" required>
            <Radio.Group v-if="addresses.length" v-model:value="letter.selectedAddressId" class="address-list" :disabled="submitting || savingAddress || !options.canApply">
              <Radio v-for="address in addresses" :key="address.id" :value="address.id" class="address-option"><span>{{ addressSummary(address) }}</span><span> {{ address.recipientName }} ({{ address.recipientPhone }})</span><span v-if="address.defaultFlag" class="default-address">默认地址</span></Radio>
            </Radio.Group>
            <div v-else class="empty-address">暂无收件地址</div>
            <Button type="dashed" block class="new-address-button" :disabled="submitting || savingAddress || !options.canApply" @click="handleAddressOpen(letter)">使用新地址</Button>
          </FormItem>
        </template>
      </section>
      <Button type="dashed" block :disabled="submitting || savingAddress || !options.canApply || !typeOptions.length || letters.length >= 50" @click="handleAdd"><PlusOutlined />添加函件</Button>
      <div v-if="letters.length >= 50" class="limit-notice">每次最多申请50封函件</div>
    </Form>
    <template #append-footer><Button type="primary" :loading="submitting" :disabled="loading || failed || savingAddress || contentOpened || addressOpened || !options?.canApply || !typeOptions.length" @click="handleSubmit">提交申请</Button></template>
  </Drawer>
  <CaseLetterContentModal ref="contentModal" @saved="handleContentSaved" @opened="contentOpened = $event" />
  <CaseLetterAddressDrawer ref="addressDrawer" @saved="handleAddressSaved" @opened="addressOpened = $event" @busy="handleAddressBusy" />
</template>

<style scoped>
.letter-form { width: 100%; max-width: 760px; margin: 0 auto; padding: 16px 4px; }
.loading { display: block; padding: 40px; }
.case-title { margin: 0 0 24px; font-size: 16px; font-weight: 600; text-align: left; overflow-wrap: anywhere; }
.full-width { width: 100%; }
.letter-card { margin-bottom: 20px; padding: 16px 20px 4px; border: 1px solid hsl(var(--border)); border-radius: 8px; background: hsl(var(--muted) / 30%); }
.card-heading { display: flex; justify-content: space-between; align-items: center; margin-bottom: 20px; }
.card-heading h3 { margin: 0; color: hsl(var(--primary)); font-size: 15px; font-weight: 500; }
.content-summary { max-height: 110px; margin-bottom: 10px; overflow: auto; white-space: pre-wrap; overflow-wrap: anywhere; color: hsl(var(--muted-foreground)); }
.delivery-notice { margin: -6px 0 20px 25%; }
.address-list { display: grid; width: 100%; gap: 12px; }
.address-option { display: flex; align-items: flex-start; white-space: normal; overflow-wrap: anywhere; }
.default-address { margin-left: 8px; color: hsl(var(--muted-foreground)); }
.empty-address { padding: 8px 0 14px; color: hsl(var(--muted-foreground)); }
.new-address-button { margin-top: 14px; }
.limit-notice { margin-top: 8px; color: hsl(var(--muted-foreground)); text-align: center; }
@media (max-width: 639px) {
  .letter-card { padding: 12px 12px 0; }
  .letter-form :deep(.ant-form-item-label) { text-align: left; }
  .delivery-notice { margin-left: 0; }
}
</style>
