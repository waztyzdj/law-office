<script setup lang="ts">
import type {
  CaseInvoiceAllocationMember,
  CaseInvoiceApplyRequest,
  CaseInvoiceOptions,
} from '#/api/case/finance';
import type { DictOption } from '#/api/system/dict';

import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue';
import { useVbenDrawer } from '@vben/common-ui';
import {
  Alert,
  Button,
  DatePicker,
  Form,
  FormItem,
  Input,
  InputNumber,
  Modal,
  Radio,
  Select,
  Tag,
  message,
} from 'ant-design-vue';
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons-vue';

import {
  applyCaseInvoice,
  getCaseInvoiceOptions,
  saveCaseInvoiceAddress,
} from '#/api/case/finance';
import { listDictOptionsByCode } from '#/api/system/dict';

interface InvoiceAddress {
  id?: string;
  recipientName: string;
  recipientPhone: string;
  province: string;
  city: string;
  district: string;
  detailAddress: string;
  postalCode?: string;
  defaultFlag: boolean;
}

const props = defineProps<{ caseId: string }>();
const emit = defineEmits<{ saved: []; busy: [value: boolean] }>();
const addressOpened = ref(false);
const addressEditingExisting = ref(false);
const loading = ref(false);
const serviceLoading = ref(false);
const submitting = ref(false);
const savingAddress = ref(false);
const options = ref<CaseInvoiceOptions>();
const serviceOptions = ref<DictOption[]>([]);
const serviceError = ref(false);
const address = ref<InvoiceAddress>();
const selectedAddressId = ref<string>();
const addressDraft = reactive<InvoiceAddress>(emptyAddress());
const allocationDialogOpen = ref(false);
const editingAllocationIndex = ref<number>();
const allocationDraft = reactive<{ subjectId: string; share?: number }>({ subjectId: '', share: undefined });
let invocation = 0;
let serviceInvocation = 0;
const currency = new Intl.NumberFormat('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

const [Drawer, drawer] = useVbenDrawer({
  title: '申请发票',
  zIndex: 1100,
  class: 'w-full md:w-[50vw]! md:max-w-none!',
  closeOnClickModal: true,
  onBeforeClose: () => !addressOpened.value,
  onOpenChange: (open) => {
    if (!open) invocation++;
  },
});
const [AddressDrawer, addressDrawer] = useVbenDrawer({
  zIndex: 1200,
  class: 'w-full md:w-[50vw]! md:max-w-none!',
  confirmText: '保存',
  closeOnClickModal: true,
  onConfirm: handleAddressSave,
  onOpenChange: (open) => {
    addressOpened.value = open;
  },
});

const form = reactive<CaseInvoiceApplyRequest>({
  caseId: '',
  revision: 0,
  partyId: '',
  identityNumber: '',
  generalTaxpayer: false,
  contactAddress: '',
  contactPhone: '',
  amount: 0,
  allocationMode: 'ratio',
  allocations: [],
  serviceItem: '',
  quantity: 1,
  paid: true,
  collectionMethod: 'pickup',
});

const selectedParty = computed(() =>
  options.value?.parties.find((party) => party.id === form.partyId),
);
const hasCourierAddress = computed(() =>
  Boolean(address.value?.recipientName && address.value?.recipientPhone
    && address.value?.province && address.value?.city && address.value?.district
    && address.value?.detailAddress),
);
const addressSummary = (item: InvoiceAddress) =>
  [item.province, item.city, item.district, item.detailAddress].filter(Boolean).join(' ');
const getDatePopupContainer = (trigger: HTMLElement) => trigger.parentElement ?? trigger;
const allocationMember = computed(() => options.value?.allocationMembers?.find(
  (member) => member.id === allocationDraft.subjectId,
));
const allocationMemberOptions = computed(() => {
  const selectedIds = new Set(form.allocations
    .filter((_item, index) => index !== editingAllocationIndex.value)
    .map((item) => item.subjectId));
  return (options.value?.allocationMembers ?? [])
    .filter((member) => !selectedIds.has(member.id))
    .map((member) => ({ label: `${relationLabel(member.relationType)}：${member.name}`, value: member.id }));
});
const allocationTotalRatio = computed(() => form.allocations.reduce(
  (total, _item, index) => total + previewAllocationRatio(index),
  0,
));
const allocationTotalAmount = computed(() => form.allocations.reduce(
  (total, _item, index) => total + previewAllocationAmountCents(index),
  0,
) / 100);
const allocationComplete = computed(() => form.allocations.length > 0
  && (form.allocationMode === 'ratio'
    ? form.allocations.every((item) => Number(item.ratio ?? 0) > 0)
      && form.allocations.every((_item, index) => previewAllocationAmountCents(index) >= 1)
      && Math.abs(allocationTotalRatio.value - 100) < 0.00005
    : form.allocations.every((item) => Number(item.amount ?? 0) > 0)
      && toCents(allocationTotalAmount.value) === toCents(form.amount)));
const canSubmit = computed(() => !loading.value && !!options.value?.parties.length
  && !serviceLoading.value && serviceOptions.value.length > 0
  && !addressOpened.value && !savingAddress.value && allocationComplete.value);

watch(() => form.partyId, (partyId) => {
  form.identityNumber = options.value?.parties.find((party) => party.id === partyId)?.identityNumber ?? '';
});

function emptyAddress(): InvoiceAddress {
  return {
    id: undefined,
    recipientName: '', recipientPhone: '', province: '', city: '', district: '',
    detailAddress: '', postalCode: '', defaultFlag: false,
  };
}

function resetForm() {
  const currentUserId = options.value?.currentUserId;
  const defaultMember = options.value?.allocationMembers?.find((member) => member.id === currentUserId);
  Object.assign(form, {
    caseId: props.caseId,
    revision: options.value?.revision ?? 0,
    partyId: options.value?.parties[0]?.id ?? '',
    identityNumber: options.value?.parties[0]?.identityNumber ?? '',
    generalTaxpayer: false,
    contactAddress: '',
    contactPhone: '',
    amount: 0,
    allocationMode: 'ratio',
    allocations: defaultMember ? [{ subjectId: defaultMember.id, ratio: 100 }] : [],
    serviceItem: '',
    quantity: 1,
    unit: undefined,
    specification: undefined,
    paid: true,
    payer: undefined,
    paidAt: undefined,
    email: undefined,
    contractId: undefined,
    collectionMethod: 'pickup',
    pickupLocation: '',
    remark: undefined,
    financeRemark: undefined,
  });
  address.value = undefined;
  const defaultAddress = options.value?.addresses?.find((item) => item.defaultFlag)
    ?? options.value?.addresses?.[0];
  if (defaultAddress) {
    address.value = { ...defaultAddress };
    selectedAddressId.value = defaultAddress.id;
  } else {
    selectedAddressId.value = undefined;
  }
}

function relationLabel(relationType: CaseInvoiceAllocationMember['relationType']) {
  return ({ lead_lawyer: '主办律师', co_lawyer: '协办律师', legal_assistant: '律助' })[relationType];
}

function toCents(value: number) {
  return Math.round((value + Number.EPSILON) * 100);
}

function amountFromRatio(ratio: number) {
  return Math.round(toCents(Number(form.amount || 0)) * ratio / 100);
}

function largestAllocationIndex(values: number[]) {
  return values.reduce((largestIndex, value, index) =>
    value > (values[largestIndex] ?? 0) ? index : largestIndex, 0);
}

function previewAllocationAmountCents(index: number, mode = form.allocationMode, allocations = form.allocations) {
  const totalCents = toCents(Number(form.amount || 0));
  if (mode === 'amount') return toCents(Number(allocations[index]?.amount ?? 0));
  const ratios = allocations.map((item) => Number(item.ratio ?? 0));
  if (Math.round(ratios.reduce((total, ratio) => total + ratio, 0) * 10_000) !== 1_000_000) {
    return amountFromRatio(ratios[index] ?? 0);
  }
  const balancingIndex = largestAllocationIndex(ratios);
  if (index === balancingIndex) {
    const otherCents = ratios.reduce((total, ratio, itemIndex) => itemIndex === balancingIndex
      ? total : total + amountFromRatio(ratio), 0);
    return Math.max(0, totalCents - otherCents);
  }
  return amountFromRatio(ratios[index] ?? 0);
}

function previewAllocationRatio(index: number, mode = form.allocationMode, allocations = form.allocations) {
  if (mode === 'ratio') return Number(allocations[index]?.ratio ?? 0);
  const totalCents = toCents(Number(form.amount || 0));
  if (totalCents <= 0) return 0;
  const amountCents = allocations.map((item) => toCents(Number(item.amount ?? 0)));
  if (amountCents.reduce((total, amount) => total + amount, 0) !== totalCents) {
    return Math.floor((amountCents[index] ?? 0) * 1_000_000 / totalCents) / 10_000;
  }
  const balancingIndex = largestAllocationIndex(amountCents);
  if (index === balancingIndex) {
    const otherRatio = amountCents.reduce((total, amount, itemIndex) => itemIndex === balancingIndex
      ? total : total + Math.floor(amount * 1_000_000 / totalCents), 0);
    return Math.max(0, (1_000_000 - otherRatio) / 10_000);
  }
  return Math.floor((amountCents[index] ?? 0) * 1_000_000 / totalCents) / 10_000;
}

function allocationAmount(_item: CaseInvoiceApplyRequest['allocations'][number], index: number) {
  return previewAllocationAmountCents(index) / 100;
}

function allocationRatio(_item: CaseInvoiceApplyRequest['allocations'][number], index: number) {
  return previewAllocationRatio(index);
}

function changeAllocationMode(mode: 'ratio' | 'amount') {
  if (mode === form.allocationMode) return;
  if (mode === 'amount') {
    form.allocations = form.allocations.map((item) => ({
      subjectId: item.subjectId,
      amount: previewAllocationAmountCents(form.allocations.indexOf(item), 'ratio') / 100,
    }));
  } else {
    const previous = [...form.allocations];
    const values = previous.map((_item, index) => previewAllocationAmountCents(index, 'amount', previous));
    form.allocations = previous.map((item, index) => ({
      subjectId: item.subjectId,
      amount: (values[index] ?? 0) / 100,
    }));
    const balancingIndex = largestAllocationIndex(values);
    const ratios = form.allocations.map((_item, index) => index === balancingIndex
      ? 0
      : Math.floor((values[index] ?? 0) * 1_000_000 / toCents(Number(form.amount || 0))));
    ratios[balancingIndex] = Math.max(0, 1_000_000 - ratios.reduce((total, value) => total + value, 0));
    form.allocations = form.allocations.map((item, index) => ({ subjectId: item.subjectId, ratio: (ratios[index] ?? 0) / 10_000 }));
  }
  form.allocationMode = mode;
}

function handleAllocationModeChange(event: { target?: { value?: unknown } }) {
  const mode = event.target?.value;
  if (mode === 'ratio' || mode === 'amount') changeAllocationMode(mode);
}

function findAllocationMember(subjectId: string) {
  return options.value?.allocationMembers.find((member) => member.id === subjectId);
}

function allocationSubjectName(subjectId: string) {
  const member = findAllocationMember(subjectId);
  return member ? `${relationLabel(member.relationType)}：${member.name}` : '成员已移出本案';
}

function allocationContact(subjectId: string) {
  return findAllocationMember(subjectId)?.contact || '';
}

function openAllocationDialog(index?: number) {
  editingAllocationIndex.value = index;
  const allocation = index === undefined ? undefined : form.allocations[index];
  allocationDraft.subjectId = allocation?.subjectId ?? '';
  allocationDraft.share = allocation
    ? form.allocationMode === 'ratio' ? allocation.ratio : allocation.amount
    : undefined;
  allocationDialogOpen.value = true;
}

function saveAllocation() {
  if (!allocationDraft.subjectId || !allocationMember.value) {
    message.warning('请选择分配人员');
    return;
  }
  if (!Number.isFinite(allocationDraft.share) || Number(allocationDraft.share) <= 0) {
    message.warning(form.allocationMode === 'ratio' ? '请输入大于 0 的分配比例' : '请输入大于 0 的分配金额');
    return;
  }
  const share = Number(allocationDraft.share);
  if (form.allocationMode === 'ratio' && share > 100) {
    message.warning('单人分配比例不能超过 100%');
    return;
  }
  if (form.allocationMode === 'amount' && toCents(share) > toCents(form.amount)) {
    message.warning('单人分配金额不能超过发票金额');
    return;
  }
  const allocation = form.allocationMode === 'ratio'
    ? { subjectId: allocationDraft.subjectId, ratio: share }
    : { subjectId: allocationDraft.subjectId, amount: share };
  if (editingAllocationIndex.value === undefined) form.allocations.push(allocation);
  else form.allocations.splice(editingAllocationIndex.value, 1, allocation);
  allocationDialogOpen.value = false;
}

function removeAllocation(index: number) {
  form.allocations.splice(index, 1);
}

async function loadServiceOptions() {
  const current = invocation;
  const serviceRequest = ++serviceInvocation;
  serviceLoading.value = true;
  serviceError.value = false;
  try {
    const result = await listDictOptionsByCode('case_invoice_service_item');
    if (current === invocation && serviceRequest === serviceInvocation) serviceOptions.value = result;
  } catch {
    if (current !== invocation || serviceRequest !== serviceInvocation) return;
    serviceOptions.value = [];
    serviceError.value = true;
  } finally {
    if (current === invocation && serviceRequest === serviceInvocation) serviceLoading.value = false;
  }
}

async function loadOptions(caseId: string, current: number) {
  loading.value = true;
  const [optionsResult] = await Promise.allSettled([
    getCaseInvoiceOptions(caseId), loadServiceOptions(),
  ]);
  if (current !== invocation) return;
  if (optionsResult.status === 'fulfilled') {
    options.value = optionsResult.value;
    resetForm();
  } else {
    options.value = undefined;
  }
  loading.value = false;
}

function open() {
  if (submitting.value || savingAddress.value) return;
  const current = ++invocation;
  drawer.open();
  options.value = undefined;
  serviceOptions.value = [];
  resetForm();
  void loadOptions(props.caseId, current);
}

function handleAddressOpen(createNew = false) {
  addressEditingExisting.value = !createNew && Boolean(address.value?.id);
  Object.assign(addressDraft, addressEditingExisting.value && address.value ? { ...address.value } : emptyAddress());
  addressDrawer.setState({ title: addressEditingExisting.value ? '修改地址' : '添加信息' }).open();
}

function handleAddressSelect(value: unknown) {
  const id = typeof value === 'string' || typeof value === 'number' ? String(value) : undefined;
  const selected = options.value?.addresses.find((item) => item.id === id);
  address.value = selected ? { ...selected } : undefined;
  selectedAddressId.value = id;
}

async function handleAddressSave() {
  if (savingAddress.value) return;
  const phone = addressDraft.recipientPhone.trim();
  if (!addressDraft.recipientName.trim() || !/^1\d{10}$/.test(phone)
    || !addressDraft.province.trim() || !addressDraft.city.trim()
    || !addressDraft.district.trim() || !addressDraft.detailAddress.trim()) {
    message.warning('请完整填写收件人、手机号、省市区和详细地址');
    return;
  }
  savingAddress.value = true;
  drawer.lock();
  addressDrawer.lock();
  emit('busy', true);
  try {
    const saved = await saveCaseInvoiceAddress({
      ...addressDraft,
      caseId: props.caseId,
      id: addressDraft.id,
      recipientName: addressDraft.recipientName.trim(),
      recipientPhone: phone,
      province: addressDraft.province.trim(),
      city: addressDraft.city.trim(),
      district: addressDraft.district.trim(),
      detailAddress: addressDraft.detailAddress.trim(),
    });
    address.value = saved;
    selectedAddressId.value = saved.id;
    if (options.value) {
      options.value.addresses = [saved, ...(options.value.addresses ?? [])
        .filter((item) => item.id !== saved.id)
        .map((item) => saved.defaultFlag ? { ...item, defaultFlag: false } : item)];
    }
    await addressDrawer.close();
  } catch {
    message.error('快递地址保存失败，请重试');
  } finally {
    addressDrawer.unlock();
    drawer.unlock();
    savingAddress.value = false;
    emit('busy', false);
  }
}

function validateForm() {
  if (!options.value || !form.partyId || !selectedParty.value) {
    message.warning('请选择发票单位名称/姓名');
    return false;
  }
  if (!form.identityNumber.trim()) {
    message.warning(selectedParty.value.partyType === 'person' ? '请填写身份证号' : '请填写税务登记号');
    return false;
  }
  if (!form.contactAddress.trim() || !form.contactPhone.trim()) {
    message.warning('请填写联系地址和联系电话');
    return false;
  }
  if (!Number.isFinite(form.amount) || form.amount <= 0
    || Math.abs(form.amount * 100 - Math.round(form.amount * 100)) > 0.000001) {
    message.warning('请输入有效开票金额，最多两位小数');
    return false;
  }
  if (!allocationComplete.value) {
    message.warning(form.allocationMode === 'ratio'
      ? '分配比例合计必须为 100%'
      : '分配金额合计必须等于发票金额');
    return false;
  }
  if (!form.serviceItem || !serviceOptions.value.some((item) => item.value === form.serviceItem)) {
    message.warning('请选择服务项目');
    return false;
  }
  if (!Number.isInteger(form.quantity) || form.quantity < 1) {
    message.warning('数量必须是大于 0 的整数');
    return false;
  }
  if (form.paid && (!form.payer?.trim() || !form.paidAt)) {
    message.warning('请填写付款人和付款时间');
    return false;
  }
  if (form.email?.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
    message.warning('请输入有效邮箱');
    return false;
  }
  if (form.contactPhone.trim() && !/^(1\d{10}|0\d{2,3}-?\d{7,8})$/.test(form.contactPhone.trim())) {
    message.warning('请输入有效联系电话');
    return false;
  }
  if (form.collectionMethod === 'pickup' && !form.pickupLocation?.trim()) {
    message.warning('请填写取件地点');
    return false;
  }
  if (form.collectionMethod === 'courier' && !hasCourierAddress.value) {
    message.warning('请填写快递收件地址');
    return false;
  }
  return true;
}

async function handleSubmit() {
  if (submitting.value || !canSubmit.value || !validateForm()) return;
  submitting.value = true;
  drawer.lock();
  emit('busy', true);
  try {
    const confirmed = await new Promise<boolean>((resolve) => {
      Modal.confirm({
        title: '确认提交',
        content: '确认提交发票申请吗？',
        okText: '确认提交',
        cancelText: '取消',
        zIndex: 1200,
        onOk: () => resolve(true),
        onCancel: () => resolve(false),
      });
    });
    if (!confirmed) return;
    const payload: CaseInvoiceApplyRequest = {
      ...form,
      allocations: form.allocations.map((item) => form.allocationMode === 'ratio'
        ? { subjectId: item.subjectId, ratio: Number(item.ratio) }
        : { subjectId: item.subjectId, amount: Number(item.amount) }),
      identityNumber: form.identityNumber.trim(),
      contactAddress: form.contactAddress.trim(),
      contactPhone: form.contactPhone.trim(),
      serviceItem: form.serviceItem,
      email: form.email?.trim() || undefined,
      payer: form.paid ? form.payer?.trim() : undefined,
      paidAt: form.paid ? form.paidAt : undefined,
      pickupLocation: form.collectionMethod === 'pickup' ? form.pickupLocation?.trim() : undefined,
      recipientName: form.collectionMethod === 'courier' ? address.value?.recipientName : undefined,
      recipientPhone: form.collectionMethod === 'courier' ? address.value?.recipientPhone : undefined,
      province: form.collectionMethod === 'courier' ? address.value?.province : undefined,
      city: form.collectionMethod === 'courier' ? address.value?.city : undefined,
      district: form.collectionMethod === 'courier' ? address.value?.district : undefined,
      detailAddress: form.collectionMethod === 'courier' ? address.value?.detailAddress : undefined,
      postalCode: form.collectionMethod === 'courier' ? address.value?.postalCode : undefined,
    };
    await applyCaseInvoice(payload);
    await drawer.close();
    message.success('发票申请已提交');
    emit('saved');
  } finally {
    drawer.unlock();
    submitting.value = false;
    emit('busy', false);
  }
}

onBeforeUnmount(() => {
  invocation++;
  serviceInvocation++;
});
defineExpose({ open });
</script>

<template>
  <Drawer>
    <div v-if="loading" class="invoice-loading">正在加载案件及委托人信息…</div>
    <Alert v-else-if="!options" type="error" show-icon message="发票申请信息加载失败" description="请关闭抽屉后重试。" />
    <Form v-else :label-col="{ span: 6 }" :wrapper-col="{ span: 18 }" class="invoice-form">
      <h3 class="case-title">{{ options.caseTitle }}</h3>
      <FormItem label="单位名称/姓名" required>
        <Select
          v-model:value="form.partyId" :options="options.parties.map((party) => ({ label: party.name, value: party.id }))"
          :disabled="submitting || options.parties.length === 0" placeholder="请选择委托人"
        />
      </FormItem>
      <FormItem label="一般纳税人">
        <Radio.Group v-model:value="form.generalTaxpayer" :disabled="submitting">
          <Radio :value="true">是</Radio><Radio :value="false">否</Radio>
        </Radio.Group>
      </FormItem>
      <FormItem :label="selectedParty?.partyType === 'person' ? '身份证号' : '税务登记号'" required>
        <Input v-model:value="form.identityNumber" :disabled="submitting" :placeholder="selectedParty?.partyType === 'person' ? '请输入身份证号' : '请输入税务登记号'" />
      </FormItem>
      <FormItem label="联系地址" required><Input v-model:value="form.contactAddress" :disabled="submitting" placeholder="请输入联系地址" /></FormItem>
      <FormItem label="联系电话" required><Input v-model:value="form.contactPhone" :disabled="submitting" placeholder="请输入联系电话" /></FormItem>
      <FormItem label="开票金额" required>
        <InputNumber v-model:value="form.amount" :min="0.01" :precision="2" :controls="false" :disabled="submitting" addon-after="元" class="full-width" />
      </FormItem>
      <FormItem label="服务项目" required>
        <Select v-model:value="form.serviceItem" :loading="serviceLoading" :disabled="submitting || serviceLoading || serviceOptions.length === 0" :options="serviceOptions" placeholder="请选择服务项目" />
        <Alert v-if="serviceError" class="mt-2" type="error" show-icon message="服务项目加载失败" />
        <Alert v-else-if="!serviceLoading && serviceOptions.length === 0" class="mt-2" type="warning" show-icon message="暂无服务项目，请先配置共用字典" />
        <Button v-if="serviceError" type="link" class="retry-button" :disabled="serviceLoading" @click="loadServiceOptions">重试</Button>
      </FormItem>
      <FormItem label="数量" required><InputNumber v-model:value="form.quantity" :min="1" :precision="0" :disabled="submitting" :controls="false" class="full-width" /></FormItem>
      <FormItem label="单位"><Input v-model:value="form.unit" :disabled="submitting" placeholder="请输入服务项目的单位" /></FormItem>
      <FormItem label="规格型号"><Input v-model:value="form.specification" :disabled="submitting" placeholder="请输入服务项目的规格型号" /></FormItem>
      <FormItem label="是否已缴款" required>
        <Radio.Group v-model:value="form.paid" :disabled="submitting">
          <Radio :value="true">是</Radio><Radio :value="false">否</Radio>
        </Radio.Group>
      </FormItem>
      <template v-if="form.paid">
        <FormItem label="付款人" required><Input v-model:value="form.payer" :disabled="submitting" placeholder="请输入付款人姓名" /></FormItem>
        <FormItem label="付款时间" required>
          <div class="payment-date-field">
            <DatePicker
              v-model:value="form.paidAt" format="YYYY-MM-DD" value-format="YYYY-MM-DD"
              :disabled="submitting" :get-popup-container="getDatePopupContainer"
              :popup-style="{ zIndex: 1110 }" placeholder="请选择付款时间" class="full-width"
            />
          </div>
        </FormItem>
      </template>
      <FormItem label="邮箱"><Input v-model:value="form.email" :disabled="submitting" placeholder="请输入邮箱" /></FormItem>
      <FormItem v-if="options.contracts.length > 0" label="关联合同">
        <Select v-model:value="form.contractId" allow-clear :disabled="submitting" placeholder="请选择关联合同" :options="options.contracts.map((contract) => ({ label: contract.name, value: contract.id }))" />
      </FormItem>
      <FormItem label="取件方式" required>
        <Radio.Group v-model:value="form.collectionMethod" :disabled="submitting">
          <Radio value="pickup">自取</Radio><Radio value="courier">快递</Radio>
        </Radio.Group>
      </FormItem>
      <FormItem v-if="form.collectionMethod === 'pickup'" label="取件地点" required>
        <Input v-model:value="form.pickupLocation" :disabled="submitting" placeholder="请输入取件地点" />
      </FormItem>
      <FormItem v-else label="寄送至" required>
        <Radio.Group
          v-if="options.addresses.length" v-model:value="selectedAddressId" class="address-list"
          :disabled="submitting" @change="handleAddressSelect($event.target.value)"
        >
          <div
            v-for="item in options.addresses" :key="item.id" class="address-card"
            :class="{ 'address-card-selected': selectedAddressId === item.id }"
          >
            <Radio :value="item.id" class="address-option">
              <span class="address-info">
                <span class="address-header">
                  <strong>{{ item.recipientName }}</strong>
                  <span class="address-phone">{{ item.recipientPhone }}</span>
                  <Tag v-if="item.defaultFlag" color="blue" class="default-address">默认地址</Tag>
                </span>
                <span class="long-text">{{ addressSummary(item) }}</span>
              </span>
            </Radio>
            <Button
              v-if="selectedAddressId === item.id" type="link" class="address-action"
              :disabled="submitting" @click="handleAddressOpen()"
            >修改</Button>
          </div>
        </Radio.Group>
        <div v-else class="empty-address">暂无收件地址</div>
        <Button type="dashed" block class="address-add" :disabled="submitting" @click="handleAddressOpen(true)">
          <PlusOutlined /> 新增地址
        </Button>
      </FormItem>
      <FormItem label="备注"><Input.TextArea v-model:value="form.remark" :rows="3" :maxlength="1000" show-count :disabled="submitting" placeholder="请输入您想填写至发票备注中的内容" class="textarea-count" /></FormItem>
      <FormItem label="财务附言"><Input.TextArea v-model:value="form.financeRemark" :rows="3" :maxlength="1000" show-count :disabled="submitting" placeholder="请输入您想给财务的备注信息" class="textarea-count" /></FormItem>
      <FormItem label="比例/金额分配" required>
        <div class="allocation-editor">
          <Alert
            type="warning" show-icon
            :message="form.allocationMode === 'ratio' ? '分配比例合计必须为 100%' : '分配金额合计必须等于发票金额'"
          />
          <div class="allocation-mode">
            <span>分配方式</span>
            <Radio.Group :value="form.allocationMode" :disabled="submitting" @change="handleAllocationModeChange">
              <Radio value="ratio">比例分配</Radio>
              <Radio value="amount">金额分配</Radio>
            </Radio.Group>
          </div>
          <div class="allocation-table">
            <div class="allocation-table-head">
              <span>分配主体</span><span>分配比例</span><span>分配金额</span><span>操作</span>
            </div>
            <div v-for="(item, index) in form.allocations" :key="item.subjectId" class="allocation-table-row">
              <div class="allocation-person">
                <strong>{{ allocationSubjectName(item.subjectId) }}</strong>
                <span v-if="allocationContact(item.subjectId)">{{ allocationContact(item.subjectId) }}</span>
              </div>
              <span>{{ allocationRatio(item, index).toFixed(4).replace(/0+$/, '').replace(/\.$/, '') }}%</span>
              <span>¥ {{ currency.format(allocationAmount(item, index)) }}</span>
              <div class="allocation-actions">
                <Button type="link" :disabled="submitting" @click="openAllocationDialog(index)">编辑</Button>
                <Button type="link" danger :disabled="submitting" @click="removeAllocation(index)"><DeleteOutlined /> 删除</Button>
              </div>
            </div>
            <Button type="dashed" block :disabled="submitting || form.amount <= 0" @click="openAllocationDialog()">
              <PlusOutlined /> 添加分配人员
            </Button>
            <div class="allocation-total" :class="{ 'allocation-total-invalid': !allocationComplete }">
              <span>当前分配</span>
              <span>{{ allocationTotalRatio.toFixed(4).replace(/0+$/, '').replace(/\.$/, '') }}%</span>
              <span>¥ {{ currency.format(allocationTotalAmount) }}</span>
              <span v-if="allocationComplete">已平衡</span>
              <span v-else>未平衡</span>
            </div>
          </div>
        </div>
      </FormItem>
    </Form>

    <template #footer>
      <Button :disabled="submitting || savingAddress || addressOpened" @click="drawer.close()">取消</Button>
      <Button type="primary" :loading="submitting" :disabled="!canSubmit" @click="handleSubmit">确定</Button>
    </template>

    <Modal
      v-model:open="allocationDialogOpen" :title="editingAllocationIndex === undefined ? '添加分配人员' : '编辑分配人员'"
      :footer="null" :mask-closable="false" :keyboard="!submitting" :z-index="1200"
    >
      <Form :label-col="{ span: 6 }" :wrapper-col="{ span: 18 }" class="allocation-dialog-form">
        <FormItem label="姓名" required>
          <Select
            v-model:value="allocationDraft.subjectId" :options="allocationMemberOptions"
            :disabled="submitting" placeholder="请选择本案律师或律助"
          />
        </FormItem>
        <FormItem label="联系方式">
          <Input :value="allocationMember?.contact ?? ''" disabled placeholder="选择人员后显示联系方式" />
        </FormItem>
        <FormItem :label="form.allocationMode === 'ratio' ? '分配比例' : '分配金额'" required>
          <InputNumber
            v-model:value="allocationDraft.share" :min="0.0001" :max="form.allocationMode === 'ratio' ? 100 : form.amount"
            :precision="form.allocationMode === 'ratio' ? 4 : 2" :controls="false" :disabled="submitting"
            :addon-after="form.allocationMode === 'ratio' ? '%' : '元'" class="full-width"
          />
        </FormItem>
      </Form>
      <div class="allocation-dialog-footer">
        <Button :disabled="submitting" @click="allocationDialogOpen = false">取消</Button>
        <Button type="primary" :disabled="submitting" @click="saveAllocation">保存</Button>
      </div>
    </Modal>

    <AddressDrawer>
      <Form :label-col="{ span: 6 }" :wrapper-col="{ span: 18 }" class="address-form">
        <FormItem label="默认地址">
          <Radio.Group v-model:value="addressDraft.defaultFlag" :disabled="submitting || savingAddress">
            <Radio :value="false">否</Radio><Radio :value="true">是</Radio>
          </Radio.Group>
        </FormItem>
        <FormItem label="收件人" required><Input v-model:value="addressDraft.recipientName" :disabled="submitting || savingAddress" placeholder="请输入" /></FormItem>
        <FormItem label="手机号" required><Input v-model:value="addressDraft.recipientPhone" :maxlength="11" :disabled="submitting || savingAddress" placeholder="请输入" /></FormItem>
        <FormItem label="省/市/区" required>
          <div class="region-inputs">
            <Input v-model:value="addressDraft.province" :disabled="submitting || savingAddress" placeholder="省份" />
            <Input v-model:value="addressDraft.city" :disabled="submitting || savingAddress" placeholder="城市" />
            <Input v-model:value="addressDraft.district" :disabled="submitting || savingAddress" placeholder="区县" />
          </div>
        </FormItem>
        <FormItem label="详细地址" required><Input v-model:value="addressDraft.detailAddress" :disabled="submitting || savingAddress" placeholder="请输入" /></FormItem>
        <FormItem label="邮政编码"><Input v-model:value="addressDraft.postalCode" :maxlength="10" :disabled="submitting || savingAddress" placeholder="请输入" /></FormItem>
      </Form>
    </AddressDrawer>
  </Drawer>
</template>

<style scoped>
.invoice-form, .address-form { width: 100%; max-width: 760px; margin: 0 auto; padding: 16px 4px; }
.allocation-dialog-form { padding-top: 20px; }
.allocation-dialog-footer { display: flex; justify-content: flex-end; gap: 8px; padding-top: 16px; border-top: 1px solid hsl(var(--border)); }
.allocation-editor { display: grid; gap: 14px; }
.allocation-mode { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 16px; }
.allocation-table { display: grid; min-width: 0; }
.allocation-table-head, .allocation-table-row, .allocation-total { display: grid; grid-template-columns: minmax(180px, 2fr) minmax(90px, 1fr) minmax(120px, 1fr) minmax(160px, 1.2fr); align-items: center; gap: 10px; padding: 10px 8px; border-bottom: 1px solid hsl(var(--border)); }
.allocation-table-head { color: hsl(var(--muted-foreground)); background: hsl(var(--muted) / 0.4); font-size: 12px; }
.allocation-person { display: grid; gap: 4px; min-width: 0; overflow-wrap: anywhere; }
.allocation-person span { color: hsl(var(--muted-foreground)); font-size: 12px; }
.allocation-actions { display: flex; flex-wrap: wrap; align-items: center; }
.allocation-total { color: hsl(var(--muted-foreground)); font-size: 12px; }
.allocation-total-invalid { color: hsl(var(--destructive)); }
.allocation-total :last-child { text-align: right; }
.allocation-table > .ant-btn { margin-top: 10px; }
.case-title { margin: 0 0 24px; font-size: 16px; font-weight: 600; text-align: left; overflow-wrap: anywhere; }
.full-width { width: 100%; }
.long-text { overflow-wrap: anywhere; }
.invoice-loading { display: grid; min-height: 180px; place-items: center; color: hsl(var(--muted-foreground)); }
.payment-date-field { position: relative; }
.address-list { display: grid; width: 100%; gap: 10px; }
.address-card { display: flex; align-items: flex-start; width: 100%; gap: 8px; padding: 12px; border: 1px solid hsl(var(--border)); border-radius: 6px; }
.address-card-selected { border-color: hsl(var(--primary)); }
.address-option { display: flex; flex: 1; align-items: flex-start; min-width: 0; margin-inline-end: 0; white-space: normal; }
.address-option :deep(> span:last-child) { flex: 1; min-width: 0; }
.address-info { display: grid; gap: 6px; min-width: 0; overflow-wrap: anywhere; }
.address-header { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 12px; }
.address-phone { color: hsl(var(--muted-foreground)); }
.default-address { margin-inline-end: 0; }
.address-action { flex-shrink: 0; padding: 0; height: auto; }
.address-add { margin-top: 12px; }
.empty-address { color: hsl(var(--muted-foreground)); }
.region-inputs { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; width: 100%; }
.retry-button { padding-inline: 0; }
.textarea-count { display: flow-root; }
@media (max-width: 600px) {
  .region-inputs { grid-template-columns: 1fr; }
  .allocation-table-head, .allocation-table-row, .allocation-total { grid-template-columns: minmax(90px, 1fr) minmax(70px, .8fr) minmax(100px, 1fr); }
  .allocation-table-head span:last-child, .allocation-total span:last-child { display: none; }
  .allocation-actions { grid-column: 1 / -1; }
}
</style>
