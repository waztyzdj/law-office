<script setup lang="ts">
import type { CaseContractApplicationAddress, CaseContractApplicationOptions } from '#/api/case/contract';

import { computed, reactive, ref } from 'vue';
import { useVbenDrawer } from '@vben/common-ui';
import { Alert, Button, Form, FormItem, Input, InputNumber, Modal, Radio, Select, Spin, message } from 'ant-design-vue';

import {
  applyCaseContract,
  getCaseContractApplicationOptions,
  saveCaseContractApplicationAddress,
} from '#/api/case/contract';

const emit = defineEmits<{ saved: []; busy: [value: boolean] }>();
const opened = ref(false);
const activeCaseId = ref('');
const loading = ref(false);
const addressSaveLoading = ref(false);
const submitting = ref(false);
const failed = ref(false);
const addressModalOpened = ref(false);
const options = ref<CaseContractApplicationOptions>();
const addresses = ref<CaseContractApplicationAddress[]>([]);
const selectedAddressId = ref<string>();
const addressDraft = reactive<CaseContractApplicationAddress>(emptyAddress());
const contractId = ref<string>();
const copies = ref(1);
const deliveryMethod = ref<'pickup' | 'express'>('pickup');
const remark = ref('');
const error = ref('');
let invocation = 0;
const selectedAddress = computed(() => addresses.value.find((address) => address.id === selectedAddressId.value));
const addressSummary = (address: CaseContractApplicationAddress) =>
  [address.province, address.city, address.district, address.detailAddress].filter(Boolean).join(' ');
const [Drawer, drawer] = useVbenDrawer({
  title: '申请合同',
  zIndex: 1100,
  class: 'w-full md:w-[50vw]! md:max-w-none!',
  closeOnClickModal: true,
  showConfirmButton: false,
  onBeforeClose: () => !addressModalOpened.value,
  onOpenChange: (open) => {
    opened.value = open;
    if (!open) {
      invocation++;
      loading.value = false;
    }
  },
});
const [AddressDrawer, addressDrawer] = useVbenDrawer({
  title: '添加信息',
  zIndex: 1200,
  class: 'w-full md:w-[50vw]! md:max-w-none!',
  confirmText: '保存',
  closeOnClickModal: true,
  onConfirm: handleAddressSave,
  onOpenChange: (open) => { addressModalOpened.value = open; },
});

function emptyAddress(): CaseContractApplicationAddress {
  return {
    recipientName: '', recipientPhone: '', province: '', city: '', district: '',
    detailAddress: '', postalCode: '', defaultFlag: false,
  };
}

function selectInitialAddress(items: CaseContractApplicationAddress[]) {
  const initialAddress = items.find((item) => item.defaultFlag) ?? items[0];
  selectedAddressId.value = initialAddress?.id;
}

async function load(caseId: string, selectedContractId?: string) {
  const current = ++invocation;
  loading.value = true;
  failed.value = false;
  error.value = '';
  try {
    const result = await getCaseContractApplicationOptions(caseId);
    if (current !== invocation || !opened.value || caseId !== activeCaseId.value) return;
    options.value = result;
    contractId.value = options.value.templates.find((item) => item.id === selectedContractId)?.id ?? options.value.templates[0]?.id;
    addresses.value = options.value.addresses ?? [];
    selectInitialAddress(addresses.value);
  } catch {
    if (current !== invocation) return;
    options.value = undefined;
    addresses.value = [];
    failed.value = true;
    error.value = '合同申请信息加载失败，请重试';
  } finally {
    if (current === invocation) loading.value = false;
  }
}

function open(caseId: string, selectedContractId?: string) {
  if (loading.value || submitting.value || addressSaveLoading.value) return;
  activeCaseId.value = caseId;
  options.value = undefined;
  addresses.value = [];
  selectedAddressId.value = undefined;
  drawer.open();
  copies.value = 1;
  deliveryMethod.value = 'pickup';
  remark.value = '';
  void load(caseId, selectedContractId);
}

async function handleApply() {
  const current = options.value;
  if (loading.value || !current?.canApply || !contractId.value || submitting.value) return;
  if (!Number.isInteger(copies.value) || copies.value < 1 || copies.value > 9999) {
    message.warning('合同份数须为 1 至 9999 的整数');
    return;
  }
  if (deliveryMethod.value === 'express' && !selectedAddress.value) {
    message.warning('请选择或添加收件地址');
    return;
  }
  submitting.value = true;
  drawer.lock();
  emit('busy', true);
  try {
    const confirmed = await new Promise<boolean>((resolve) => {
      Modal.confirm({
        title: '确认提交',
        content: '确认提交合同获取申请吗？',
        okText: '确认提交',
        cancelText: '取消',
        zIndex: 1200,
        onOk: () => resolve(true),
        onCancel: () => resolve(false),
      });
    });
    if (!confirmed) return;
    await applyCaseContract({
      caseId: current.caseId,
      revision: current.revision,
      contractId: contractId.value,
      contractType: 'formal',
      copies: copies.value,
      deliveryMethod: deliveryMethod.value,
      recipientName: deliveryMethod.value === 'express' ? selectedAddress.value?.recipientName : undefined,
      recipientPhone: deliveryMethod.value === 'express' ? selectedAddress.value?.recipientPhone : undefined,
      recipientAddress: deliveryMethod.value === 'express' && selectedAddress.value
        ? addressSummary(selectedAddress.value) : undefined,
      remark: remark.value.trim() || undefined,
    });
    message.success('合同获取申请已提交');
    await drawer.close();
    emit('saved');
  } finally {
    drawer.unlock();
    submitting.value = false;
    emit('busy', false);
  }
}

function handleAddressOpen() {
  if (submitting.value || addressSaveLoading.value) return;
  Object.assign(addressDraft, emptyAddress());
  addressDrawer.open();
}

async function handleAddressSave() {
  if (addressSaveLoading.value) return;
  const phone = addressDraft.recipientPhone.trim();
  if (!addressDraft.recipientName.trim() || !/^1\d{10}$/.test(phone)
    || !addressDraft.province.trim() || !addressDraft.city.trim()
    || !addressDraft.district.trim() || !addressDraft.detailAddress.trim()) {
    message.warning('请完整填写收件人、手机号、省市区和详细地址');
    return;
  }
  addressSaveLoading.value = true;
  addressDrawer.lock();
  drawer.lock();
  try {
    const saved = await saveCaseContractApplicationAddress({
      ...addressDraft,
      caseId: activeCaseId.value,
      recipientName: addressDraft.recipientName.trim(),
      recipientPhone: phone,
      province: addressDraft.province.trim(),
      city: addressDraft.city.trim(),
      district: addressDraft.district.trim(),
      detailAddress: addressDraft.detailAddress.trim(),
      postalCode: addressDraft.postalCode?.trim(),
    });
    addresses.value = [
      saved,
      ...addresses.value
        .filter((item) => item.id !== saved.id)
        .map((item) => saved.defaultFlag ? { ...item, defaultFlag: false } : item),
    ];
    selectedAddressId.value = saved.id;
    await addressDrawer.close();
  } catch {
    message.error('收件地址保存失败，请重试');
  } finally {
    addressDrawer.unlock();
    drawer.unlock();
    addressSaveLoading.value = false;
  }
}

defineExpose({ open });
</script>

<template>
  <Drawer>
    <div class="contract-apply-form">
    <Alert v-if="error" class="mb-4" type="error" show-icon :message="error">
      <template #action><Button type="primary" ghost @click="load(activeCaseId)">重试</Button></template>
    </Alert>
    <Spin v-else-if="loading && !options" class="loading" />
    <template v-else-if="options">
      <Form :label-col="{ span: 6 }" :wrapper-col="{ span: 18 }">
        <h3 class="case-title">{{ options.caseTitle }}</h3>
        <FormItem label="合同类型">正式合同</FormItem>
        <FormItem label="合同模板" required>
          <Select v-model:value="contractId" :options="options.templates.map((item) => ({ label: item.name, value: item.id }))"
            :disabled="submitting || !options.canApply" placeholder="请选择审核通过的正式合同" />
        </FormItem>
        <FormItem label="合同份数" required>
          <InputNumber v-model:value="copies" :min="1" :max="9999" :precision="0" :controls="false"
            :disabled="submitting || !options.canApply" class="full-width" />
        </FormItem>
        <FormItem label="备注"><Input.TextArea v-model:value="remark" :rows="2" :maxlength="1000" :disabled="submitting" /></FormItem>
        <FormItem label="领取方式" required>
          <Radio.Group v-model:value="deliveryMethod" :disabled="submitting || !options.canApply">
            <Radio value="pickup">分所自取</Radio><Radio value="express">快递</Radio>
          </Radio.Group>
        </FormItem>
        <FormItem v-if="deliveryMethod === 'pickup'" label="自取地点">{{ options.pickupLocation }}</FormItem>
        <template v-else>
          <Alert class="delivery-notice" type="warning" show-icon message="快递服务现仅支持律所邮寄给律师本人，暂不支持快递给第三方哦！" />
          <FormItem label="收件地址" required>
            <Radio.Group v-if="addresses.length" v-model:value="selectedAddressId" class="address-list" :disabled="submitting">
              <Radio v-for="address in addresses" :key="address.id" :value="address.id" class="address-option">
                <span>{{ addressSummary(address) }}</span>
                <span> {{ address.recipientName }} ({{ address.recipientPhone }})</span>
                <span v-if="address.defaultFlag" class="default-address">默认地址</span>
              </Radio>
            </Radio.Group>
            <div v-else class="empty-address">暂无收件地址</div>
            <Button type="dashed" block class="new-address-button" :disabled="submitting || !options.canApply" @click="handleAddressOpen">
              使用新地址
            </Button>
          </FormItem>
        </template>
      </Form>
    </template>
    </div>
    <template #append-footer>
      <Button type="primary" :loading="submitting"
        :disabled="loading || failed || addressModalOpened || !options?.canApply || !options?.templates.length"
        @click="handleApply">提交申请</Button>
    </template>
  </Drawer>
  <AddressDrawer>
    <Form :label-col="{ span: 6 }" :wrapper-col="{ span: 18 }" class="address-form">
      <FormItem label="默认地址">
        <Radio.Group v-model:value="addressDraft.defaultFlag" :disabled="submitting || addressSaveLoading">
          <Radio :value="false">否</Radio><Radio :value="true">是</Radio>
        </Radio.Group>
      </FormItem>
      <FormItem label="收件人" required><Input v-model:value="addressDraft.recipientName" :disabled="submitting || addressSaveLoading" placeholder="请输入" /></FormItem>
      <FormItem label="手机号" required><Input v-model:value="addressDraft.recipientPhone" :maxlength="11" :disabled="submitting || addressSaveLoading" placeholder="请输入" /></FormItem>
      <FormItem label="省/市/区" required>
        <div class="region-inputs">
          <Input v-model:value="addressDraft.province" :disabled="submitting || addressSaveLoading" placeholder="省份" />
          <Input v-model:value="addressDraft.city" :disabled="submitting || addressSaveLoading" placeholder="城市" />
          <Input v-model:value="addressDraft.district" :disabled="submitting || addressSaveLoading" placeholder="区县" />
        </div>
      </FormItem>
      <FormItem label="详细地址" required><Input v-model:value="addressDraft.detailAddress" :disabled="submitting || addressSaveLoading" placeholder="请输入" /></FormItem>
      <FormItem label="邮政编码"><Input v-model:value="addressDraft.postalCode" :maxlength="10" :disabled="submitting || addressSaveLoading" placeholder="请输入" /></FormItem>
    </Form>
  </AddressDrawer>
</template>

<style scoped>
.loading { display: block; padding: 36px 0; text-align: center; }
.full-width { width: 100%; }
.case-title { margin: 0 0 24px; font-size: 16px; font-weight: 600; text-align: left; overflow-wrap: anywhere; }
.delivery-notice { margin: -6px 0 20px 25%; }
.address-list { display: grid; width: 100%; gap: 12px; }
.address-option { display: flex; align-items: flex-start; white-space: normal; }
.default-address { margin-left: 8px; color: hsl(var(--muted-foreground)); }
.empty-address { padding: 8px 0 14px; color: hsl(var(--muted-foreground)); }
.new-address-button { margin-top: 14px; }
.contract-apply-form, .address-form { width: 100%; max-width: 660px; margin: 0 auto; padding: 16px 4px; }
.region-inputs { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; width: 100%; }
@media (max-width: 600px) {
  .delivery-notice { margin-left: 0; }
  .region-inputs { grid-template-columns: 1fr; }
}
</style>
