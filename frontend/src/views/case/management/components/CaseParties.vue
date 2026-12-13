<script setup lang="ts">
import type { Party } from '#/api/case/management';
import { computed, ref } from 'vue';
import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons-vue';
import {
  Button,
  Form,
  FormItem,
  Input,
  Modal,
  Popconfirm,
  RadioGroup,
  Select,
  message,
} from 'ant-design-vue';
import { isValidIdCard } from '#/adapter/form/id-card';
import {
  options,
  partyRoles,
  partyTypes,
} from '../constants';
import CaseFormRow from './CaseFormRow.vue';
const props = withDefaults(defineProps<{ value?: Party[]; criminal: boolean }>(), {
  value: () => [],
});
const emit = defineEmits<{ 'update:value': [Party[]] }>();
const visible = ref(false);
const index = ref(-1);
const formRef = ref<{ validate: () => Promise<unknown> } | null>(null);
const idTypes = { id_card: '身份证', other: '其他' } as const;
type IdType = keyof typeof idTypes;
const idTypeOptions = options(idTypes);
const empty = (relationType: string): Party => ({
  partyName: '',
  relationType,
  partyType: 'person',
  idType: 'id_card',
});
const form = ref<Party>(empty('entrusting'));
// 旧表单允许自由输入。仅映射下拉框的显示值，用户改选时才替换原值。
function resolveIdType(idType?: string): IdType | undefined {
  const value = idType?.trim();
  if (!value) return undefined;
  return ['id_card', '身份证', '居民身份证'].includes(value) ? 'id_card' : 'other';
}
const selectedIdType = computed({
  get(): IdType | undefined {
    return resolveIdType(form.value.idType);
  },
  set(value: IdType) {
    if (value !== resolveIdType(form.value.idType)) {
      delete form.value.idNo;
      delete form.value.maskedIdNo;
    }
    form.value.idType = value;
  },
});
const nameLabels: Record<string, string> = {
  person: '姓名',
  company: '企业名称',
  government: '政府名称',
  social_org_other: '组织名称',
};
const roleOptions = computed(() =>
  Object.entries(partyRoles)
    .filter(([value]) => props.criminal || value !== 'criminal_suspect')
    .map(([value, label]) => ({ value, label })),
);
const groups = computed(() => {
  const rows = props.value.map((party, index) => {
    const idType = resolveIdType(party.idType);
    return {
      party,
      index,
      idTypeLabel: idType ? idTypes[idType] : undefined,
      displayedIdNo: party.idNo?.trim() || party.maskedIdNo?.trim(),
      displayedCreditCode: party.unifiedSocialCreditCode?.trim() || party.maskedCreditCode?.trim(),
    };
  });
  return roleOptions.value.map((role) => ({
    ...role,
    entries: rows.filter(({ party }) => party.relationType === role.value),
  }));
});
const requiredRoles = computed(
  () =>
    new Set([
      'entrusting',
      'relative_opponent',
      ...(props.criminal ? ['criminal_suspect'] : []),
    ]),
);
const idNoRules = [
  {
    trigger: 'blur' as const,
    validator: (_rule: unknown, value: unknown) => {
      const idNo = typeof value === 'string' ? value.trim() : '';
      if (
        !idNo ||
        resolveIdType(form.value.idType) !== 'id_card' ||
        isValidIdCard(idNo)
      ) {
        return Promise.resolve();
      }
      return Promise.reject(new Error('身份证号码格式不正确'));
    },
  },
];
function open(role: string, i = -1) {
  index.value = i;
  form.value = i < 0 ? empty(role) : { ...props.value[i]! };
  visible.value = true;
}
async function save() {
  try {
    await formRef.value?.validate();
  } catch {
    return;
  }
  if (!form.value.partyName?.trim()) return message.warning('请填写当事人名称');
  const party = { ...form.value, partyName: form.value.partyName.trim() };
  if (party.partyType === 'person') {
    if (!selectedIdType.value) return message.warning('请选择证件类型');
    delete party.unifiedSocialCreditCode;
    delete party.maskedCreditCode;
  } else {
    delete party.idType;
    delete party.idNo;
    delete party.maskedIdNo;
  }
  const rows = [...props.value];
  if (index.value < 0) rows.push(party);
  else rows[index.value] = party;
  emit('update:value', rows);
  visible.value = false;
}
</script>
<template>
  <div class="grid w-full gap-4">
    <CaseFormRow
      v-for="group in groups"
      :key="group.value"
      :label="group.label"
      :required="requiredRoles.has(group.value)"
    >
      <div
        v-for="{ party, index: rowIndex, idTypeLabel, displayedIdNo, displayedCreditCode } in group.entries"
        :key="party.id || rowIndex"
        class="party-card rounded-md bg-muted"
      >
        <div class="party-details">
          <div>{{ group.label }}：{{ party.partyName }}</div>
          <template v-if="party.partyType === 'person'">
            <div>证件类型：{{ idTypeLabel }}</div>
            <div>证件号码：{{ displayedIdNo }}</div>
          </template>
          <template v-else>
            <div>主体类型：{{ partyTypes[party.partyType] }}</div>
            <div>统一社会信用代码：{{ displayedCreditCode }}</div>
          </template>
        </div>
        <div class="flex gap-1">
          <Button
            type="text"
            size="small"
            title="编辑"
            :aria-label="'编辑' + group.label + ' ' + party.partyName"
            @click="open(group.value, rowIndex)"
          >
            <template #icon><EditOutlined /></template>
          </Button>
          <Popconfirm
            title="从本次草稿中移除？"
            @confirm="emit('update:value', value.filter((_, i) => i !== rowIndex))"
          >
            <Button
              danger
              type="text"
              size="small"
              title="移除"
              :aria-label="'移除' + group.label + ' ' + party.partyName"
            >
              <template #icon><DeleteOutlined /></template>
            </Button>
          </Popconfirm>
        </div>
      </div>
      <Button block ghost type="primary" class="bg-background!" :aria-label="'添加' + group.label" @click="open(group.value)">
        <template #icon><PlusOutlined /></template>
        添加
      </Button>
    </CaseFormRow>
    <Modal
      v-model:open="visible"
      :title="index < 0 ? '添加' + partyRoles[form.relationType] : '编辑当事人'"
      :width="800"
      wrap-class-name="case-party-modal"
      ok-text="确定"
      @ok="save"
    >
      <Form
        ref="formRef"
        class="party-form"
        :model="form"
        label-align="right"
        :label-col="{ xs: 24, sm: 6, md: 5 }"
        :wrapper-col="{ xs: 24, sm: 18, md: 19 }"
        @finish="save"
      >
        <FormItem v-if="index >= 0" label="案件角色">
          <RadioGroup v-model:value="form.relationType" :options="roleOptions" />
        </FormItem>
        <FormItem label="主体类型">
          <RadioGroup v-model:value="form.partyType" :options="options(partyTypes)" />
        </FormItem>
        <FormItem
          name="partyName"
          required
          :label="nameLabels[form.partyType]"
          :rules="[{ required: true, whitespace: true, message: '请输入当事人名称' }]"
        >
          <Input v-model:value="form.partyName" :maxlength="200" />
        </FormItem>
        <template v-if="form.partyType === 'person'">
          <FormItem label="证件类型" required>
            <Select
              v-model:value="selectedIdType"
              :options="idTypeOptions"
              placeholder="请选择证件类型"
              aria-label="证件类型"
            />
          </FormItem>
          <FormItem name="idNo" label="证件号码" :rules="idNoRules">
            <Input
              v-model:value="form.idNo"
              :maxlength="256"
              :placeholder="form.maskedIdNo || '请输入证件号码'"
            />
          </FormItem>
        </template>
        <FormItem v-else label="统一社会信用代码">
          <Input
            v-model:value="form.unifiedSocialCreditCode"
            :maxlength="64"
            :placeholder="form.maskedCreditCode || '请输入统一社会信用代码'"
          />
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>
<style scoped>
@media (min-width: 768px) {
  :global(.case-party-modal .ant-modal-content) {
    padding: 28px 48px;
  }
}
.party-form :deep(.ant-radio-group) {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.party-card {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: start;
  gap: 8px;
  padding: 12px;
  margin-bottom: 8px;
}
.party-details {
  display: grid;
  gap: 4px;
  overflow-wrap: anywhere;
}
</style>
