<script setup lang="ts">
import type {
  CaseIntakeDetail,
  CaseIntakeFeeInfo,
  CaseIntakeInfo,
  IntakeFeeMethod,
} from '#/api/case/management';
import type { CaseRecord } from '#/api/case/management';
import { reactive, ref, watch } from 'vue';
import { useVbenDrawer } from '@vben/common-ui';
import {
  CheckboxGroup,
  Button,
  Form,
  FormItem,
  Input,
  InputNumber,
  RadioGroup,
  Select,
  message,
} from 'ant-design-vue';
import { getCaseIntake, saveCaseIntake } from '#/api/case/management';
import { feeMethods, options } from '../constants';

const emit = defineEmits<{ saved: [] }>();
const formRef = ref<{ validate: () => Promise<void> }>();
const caseRecord = ref<Pick<CaseRecord, 'id' | 'revision'>>();
const intakeDetail = ref<CaseIntakeDetail>();
const loading = ref(false);
const submitting = ref(false);
let invocation = 0;

const form = reactive({
  litigationStages: [] as string[],
  legalAid: false,
  overseasLegalService: null as boolean | null,
  overseasCountries: '',
  courtName: '',
  caseDescription: '',
  clientPartyId: '',
  phone: '',
  email: '',
  address: '',
  feeMethod: undefined as IntakeFeeMethod | undefined,
  targetAmount: undefined as number | undefined,
  cumulativeReceivable: undefined as number | undefined,
  supplement: '',
});

const litigationStageOptions = [
  { value: 'pre_litigation_preservation', label: '诉前保全' },
  { value: 'first_instance', label: '一审' },
  { value: 'retrial', label: '再审' },
  { value: 'execution_objection', label: '执行异议阶段' },
  { value: 'arbitration', label: '仲裁阶段' },
  { value: 'second_instance', label: '二审' },
  { value: 'litigation_preservation', label: '诉讼保全' },
  { value: 'civil_supervision', label: '民事监督' },
  { value: 'jurisdiction_objection', label: '管辖权异议阶段' },
  { value: 'protest', label: '抗诉阶段' },
  { value: 'execution', label: '执行' },
  { value: 'special_procedure', label: '特殊程序' },
];
const feeMethodOptions = options(feeMethods);
const yesNoOptions = [
  { value: true, label: '是' },
  { value: false, label: '否' },
];
watch(() => form.overseasLegalService, (value) => { if (value === false) form.overseasCountries = ''; });

const [Drawer, drawer] = useVbenDrawer({
  zIndex: 1100,
  class: 'w-full md:w-[50vw]! md:max-w-none!',
  headerClass: 'px-4! py-4! sm:px-6!',
  contentClass: 'bg-muted/40 px-4 py-1 sm:px-6',
  footerClass: 'px-4 py-3 sm:px-6',
  confirmText: '保存收案',
  closeOnClickModal: true,
  onConfirm: submit,
  onOpenChange: (open) => {
    if (!open) invocation++;
  },
});

function reset() {
  Object.assign(form, {
    litigationStages: [],
    legalAid: false,
    overseasLegalService: null,
    overseasCountries: '',
    courtName: '',
    caseDescription: '',
    clientPartyId: '',
    phone: '',
    email: '',
    address: '',
    feeMethod: undefined,
    targetAmount: undefined,
    cumulativeReceivable: undefined,
    supplement: '',
  });
}

async function open(record: Pick<CaseRecord, 'id' | 'revision'>) {
  const current = ++invocation;
  caseRecord.value = record;
  intakeDetail.value = undefined;
  reset();
  drawer.setState({ title: '收案信息', loading: true }).open();
  loading.value = true;
  try {
    const detail = await getCaseIntake(record.id);
    if (current !== invocation) return;
    intakeDetail.value = detail;
    caseRecord.value = { id: detail.caseId, revision: detail.revision };
    Object.assign(form, {
      litigationStages: [...(detail.caseInfo?.litigationStages ?? [])],
      legalAid: detail.caseInfo?.legalAid ?? false,
      overseasLegalService: detail.caseInfo?.overseasLegalService ?? null,
      overseasCountries: detail.caseInfo?.overseasLegalService ? detail.caseInfo.overseasCountries ?? '' : '',
      courtName: detail.caseInfo?.courtName ?? '',
      caseDescription: detail.caseInfo?.caseDescription ?? '',
      clientPartyId: detail.clientInfo?.clientPartyId ?? '',
      phone: detail.clientInfo?.phone ?? '',
      email: detail.clientInfo?.email ?? '',
      address: detail.clientInfo?.address ?? '',
      feeMethod: detail.feeInfo?.feeMethod ?? undefined,
      targetAmount: detail.feeInfo?.targetAmount ?? undefined,
      cumulativeReceivable: detail.feeInfo?.cumulativeReceivable ?? undefined,
      supplement: detail.feeInfo?.supplement ?? '',
    });
  } catch {
    if (current === invocation) {
      message.error('收案信息加载失败，请重试');
    }
  } finally {
    if (current === invocation) {
      loading.value = false;
      drawer.setState({ loading: false });
    }
  }
}

async function submit() {
  if (!caseRecord.value || !intakeDetail.value || submitting.value || loading.value) {
    return;
  }
  submitting.value = true;
  drawer.lock();
  try {
    await formRef.value?.validate();
    const caseInfo: CaseIntakeInfo = {
      litigationStages: [...form.litigationStages],
      legalAid: form.legalAid,
      overseasLegalService: form.overseasLegalService,
      overseasCountries: form.overseasLegalService ? form.overseasCountries.trim() : '',
      courtName: form.courtName.trim(),
      caseDescription: form.caseDescription.trim(),
    };
    const clientInfo = {
      clientPartyId: form.clientPartyId,
      phone: form.phone.trim(),
      email: form.email.trim(),
      address: form.address.trim(),
    };
    const feeInfo: CaseIntakeFeeInfo = {
      feeMethod: form.feeMethod!,
      targetAmount: form.targetAmount ?? null,
      cumulativeReceivable: form.cumulativeReceivable ?? null,
      supplement: form.supplement.trim(),
    };
    await saveCaseIntake({
      caseId: caseRecord.value.id,
      revision: caseRecord.value.revision,
      caseInfo,
      clientInfo,
      feeInfo,
    });
    message.success('收案资料已保存，请在详情页面提交审核');
    drawer.close();
    emit('saved');
  } finally {
    drawer.unlock();
    submitting.value = false;
  }
}

defineExpose({ open });
</script>

<template>
  <Drawer>
    <div v-if="intakeDetail" class="intake-form mx-auto w-full max-w-[760px] py-4 sm:py-7">
      <Form
        ref="formRef"
        :model="form"
        label-align="right"
        :label-col="{ xs: 24, sm: 7 }"
        :wrapper-col="{ xs: 24, sm: 17 }"
        :disabled="loading || submitting"
      >
        <section class="intake-section">
          <h3 class="intake-section-title">案件信息</h3>
          <FormItem
            name="litigationStages"
            label="委托阶段"
            :rules="[{ required: true, type: 'array', min: 1, message: '请选择委托阶段' }]"
          >
            <CheckboxGroup v-model:value="form.litigationStages" :options="litigationStageOptions" />
          </FormItem>
          <FormItem name="legalAid" label="是否法律援助">
            <RadioGroup v-model:value="form.legalAid" :options="yesNoOptions" />
          </FormItem>
          <FormItem
            name="overseasLegalService"
            label="是否为涉外法律服务"
            :rules="[{ required: true, message: '请选择是否为涉外法律服务' }]"
          >
            <RadioGroup v-model:value="form.overseasLegalService" :options="yesNoOptions" />
          </FormItem>
          <FormItem v-if="form.overseasLegalService === true" name="overseasCountries" label="涉外国家/地区">
            <Input v-model:value="form.overseasCountries" :maxlength="500" placeholder="请输入国家/地区，可填写多个（选填）" />
          </FormItem>
          <FormItem
            name="courtName"
            label="审理法院"
            :rules="[{ required: true, whitespace: true, message: '请输入审理法院' }]"
          >
            <Input v-model:value="form.courtName" :maxlength="200" placeholder="请输入审理法院" />
          </FormItem>
          <FormItem
            name="caseDescription"
            label="案件陈述"
            :rules="[{ required: true, whitespace: true, message: '请填写案件陈述' }]"
          >
            <Input.TextArea
              v-model:value="form.caseDescription"
              :maxlength="2000"
              :rows="4"
              show-count
              placeholder="请填写案件情况的基本说明"
            />
          </FormItem>
        </section>

        <section class="intake-section">
          <h3 class="intake-section-title">客户信息</h3>
          <FormItem
            name="clientPartyId"
            label="客户名称"
            :rules="[{ required: true, message: '请选择客户名称' }]"
          >
            <Select
              v-model:value="form.clientPartyId"
              show-search
              :options="(intakeDetail.entrustingParties ?? []).map((party) => ({ value: party.id, label: party.name }))"
              option-filter-prop="label"
              placeholder="请选择委托人"
            />
          </FormItem>
          <FormItem
            name="phone"
            label="联系电话"
            :rules="[
              { required: true, whitespace: true, message: '请输入联系电话' },
              { pattern: /^[+()\d\s-]{6,40}$/, message: '请输入有效的联系电话' },
            ]"
          >
            <Input v-model:value="form.phone" :maxlength="40" placeholder="请输入联系电话" />
          </FormItem>
          <FormItem
            name="email"
            label="邮箱地址"
            :rules="[{ type: 'email', message: '请输入有效的邮箱地址' }]"
          >
            <Input v-model:value="form.email" :maxlength="254" placeholder="请输入邮箱地址" />
          </FormItem>
          <FormItem name="address" label="地址">
            <Input v-model:value="form.address" :maxlength="500" placeholder="请输入地址" />
          </FormItem>
        </section>

        <section class="intake-section">
          <h3 class="intake-section-title">收费信息</h3>
          <FormItem
            name="feeMethod"
            label="收费方式"
            :rules="[{ required: true, message: '请选择收费方式' }]"
          >
            <Select v-model:value="form.feeMethod" :options="feeMethodOptions" placeholder="请选择收费方式" />
          </FormItem>
          <FormItem
            name="targetAmount"
            label="标的金额（元）"
            :rules="[{ required: true, type: 'number', message: '请输入标的金额' }]"
          >
            <InputNumber
              v-model:value="form.targetAmount"
              class="w-full!"
              :min="0"
              :precision="2"
              :max="9999999999999.99"
              placeholder="请输入标的金额"
            />
          </FormItem>
          <FormItem
            name="cumulativeReceivable"
            label="累计应收金额（元）"
            :rules="[{ required: true, type: 'number', message: '请输入累计应收金额' }]"
          >
            <InputNumber
              v-model:value="form.cumulativeReceivable"
              class="w-full!"
              :min="0"
              :precision="2"
              :max="9999999999999.99"
              placeholder="请输入累计应收金额"
            />
          </FormItem>
          <FormItem name="supplement" label="收费补充说明">
            <Input.TextArea
              v-model:value="form.supplement"
              :maxlength="1000"
              :rows="3"
              show-count
              placeholder="请输入案件收费补充说明信息"
            />
          </FormItem>
        </section>
      </Form>
    </div>
    <div v-else class="py-10 text-center text-muted-foreground">
      <div>{{ loading ? '正在加载收案信息…' : '收案信息加载失败' }}</div>
      <Button
        v-if="!loading && caseRecord"
        class="mt-3"
        size="small"
        @click="open(caseRecord)"
      >
        重试
      </Button>
    </div>
  </Drawer>
</template>

<style scoped>
.intake-form :deep(.ant-form-item) {
  margin-bottom: 22px;
}
.intake-section + .intake-section {
  margin-top: 28px;
}
.intake-section-title {
  border-bottom: 1px solid hsl(var(--border));
  color: hsl(var(--primary));
  font-size: 16px;
  font-weight: 500;
  margin: 0 0 22px;
  padding: 0 0 12px;
}
.intake-form :deep(.ant-checkbox-group) {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px 14px;
}
@media (max-width: 639px) {
  .intake-form :deep(.ant-form-item) {
    flex-direction: column;
    align-items: stretch;
  }
  .intake-form :deep(.ant-form-item-label) {
    padding: 0 0 4px;
    text-align: left;
  }
  .intake-form :deep(.ant-form-item-label > label) {
    height: auto;
  }
  .intake-form :deep(.ant-checkbox-group) {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
