<script setup lang="ts">
import type {
  CaseDetail,
  CaseFields,
  CaseType,
  Cause,
  Member,
  Party,
} from '#/api/case/management';
import type { DepartInfo } from '#/api/system/depart';
import type { VbenFormSchema } from '#/adapter/form';
import { computed, markRaw, nextTick, ref } from 'vue';
import { useVbenDrawer } from '@vben/common-ui';
import { useUserStore } from '@vben/stores';
import { Alert, Button, message } from 'ant-design-vue';
import { cleanFormPayload, useVbenForm } from '#/adapter/form';
import { listCauses, saveCase } from '#/api/case/management';
import { listPickerDeparts } from '#/api/system/picker';
import {
  buildTreeFromFlat,
  buildTreeSelectOptions,
} from '#/composables/Tree/useTree';
import {
  caseTypes,
  criminalTypes,
  generateCaseTitle,
  hasCause,
  options,
  sourceTypes,
} from '../constants';
import CaseMembers from './CaseMembers.vue';
import CaseParties from './CaseParties.vue';

const props = withDefaults(defineProps<{ zIndex?: number }>(), { zIndex: 1000 });
const emit = defineEmits<{ saved: [CaseDetail]; closed: [] }>();
const userStore = useUserStore();
const type = ref<CaseType>('civil');
const prior = ref<CaseDetail>();
const departments = ref<DepartInfo[]>([]),
  causes = ref<Cause[]>([]);
const failed = ref(false);
const ready = ref(false);
const saving = ref(false);
let invocation = 0;
const deptOptions = computed(() =>
  buildTreeSelectOptions(
    buildTreeFromFlat(departments.value),
    (node) => node.departName || '',
  ),
);
const causeOptions = computed(() =>
  buildTreeSelectOptions(
    buildTreeFromFlat(causes.value.filter((n) => n.status === 'enabled')),
    (n) => n.causeName,
  ),
);
const [Form, formApi] = useVbenForm({
  layout: 'horizontal',
  showDefaultActions: false,
  scrollToFirstError: true,
  commonConfig: {
    componentProps: { class: 'w-full' },
    formItemClass: 'case-form-item',
    labelClass: 'case-form-label w-28',
    colon: true,
  },
  wrapperClass: 'grid-cols-1',
  schema: [],
});

function schema(): VbenFormSchema[] {
  const treeProps = {
    allowClear: true,
    showSearch: true,
    treeNodeFilterProp: 'label',
    fieldNames: { label: 'label', value: 'value', children: 'children' },
  };
  const items: VbenFormSchema[] = [
    {
      fieldName: 'caseSerialNo',
      component: 'Input',
      label: '案件流水号',
      componentProps: {
        disabled: true,
        placeholder: '首次保存后自动生成',
      },
    },
    {
      fieldName: 'caseNo',
      component: 'Input',
      label: '案件编号',
      componentProps: {
        disabled: true,
        placeholder: '首次保存后自动生成',
      },
    },
  ];

  if (type.value === 'non_litigation' || type.value === 'bid_entry') {
    items.push({
      fieldName: 'projectName',
      component: 'Input',
      label: '项目名称',
      rules: 'required',
      componentProps: { maxlength: 30, placeholder: '请输入项目名称' },
    });
  } else {
    items.push({
      fieldName: 'caseTitle',
      component: 'Input',
      label: '案件名称',
      componentProps: {
        disabled: true,
        maxlength: 200,
        placeholder:
          type.value === 'legal_adviser'
            ? '根据委托人自动生成'
            : type.value === 'criminal'
              ? '根据犯罪嫌疑人和案由自动生成'
              : '根据委托人、利益相对方和案由自动生成',
      },
      dependencies: {
        triggerFields: ['parties', 'causeId'],
        componentProps: (values, api) => {
          const caseTitle = generateCaseTitle(
            type.value,
            values,
            causes.value,
          );
          if (values.caseTitle !== caseTitle) {
            void api.setFieldValue('caseTitle', caseTitle);
          }
          return { disabled: true };
        },
      },
    });
  }

  if (hasCause(type.value)) {
    items.push({
      fieldName: 'causeId',
      component: 'TreeSelect',
      label: '案由',
      rules: 'selectRequired',
      componentProps: { ...treeProps, treeData: causeOptions.value, placeholder: '搜索或选择案由' },
    });
  }

  if (type.value === 'non_litigation') {
    items.push(
      {
        fieldName: 'projectTypeId',
        component: 'TreeSelect',
        label: '项目类型',
        rules: 'selectRequired',
        componentProps: { ...treeProps, treeData: causeOptions.value },
      },
    );
  }

  items.push({
    fieldName: 'sourceType',
    component: 'RadioGroup',
    label: '案件来源',
    rules: 'selectRequired',
    componentProps: { class: 'w-auto', options: options(sourceTypes) },
  });
  for (const [fieldName, label] of [
    ['sourceDepartId', '提供部门'],
    ['marketDepartId', '合作市场部门'],
  ] as const) {
    items.push({
      fieldName,
      label,
      component: 'TreeSelect',
      rules: 'selectRequired',
      dependencies: {
        if: (values) => values.sourceType === 'public',
        triggerFields: ['sourceType'],
      },
      componentProps: { ...treeProps, treeData: deptOptions.value },
    });
  }

  items.push({
    fieldName: 'members',
    component: markRaw(CaseMembers),
    modelPropName: 'value',
    hideLabel: true,
    defaultValue: [],
    componentProps: (values) => ({
      publicSource: values.sourceType === 'public',
      fixedLeadLawyerName: prior.value
        ? prior.value.members.find((member) => member.relationType === 'lead_lawyer')?.userName
          || prior.value.members.find((member) => member.relationType === 'lead_lawyer')?.userId
          || '主办律师'
        : userStore.userInfo?.realName || userStore.userInfo?.username || '当前登录人',
    }),
  });
  if (type.value === 'criminal') {
    items.push({
      fieldName: 'criminalType',
      component: 'RadioGroup',
      label: '刑事类型',
      rules: 'selectRequired',
      labelClass: 'self-start',
      componentProps: { class: 'case-criminal-types', options: options(criminalTypes) },
    });
  }
  items.push(
    {
      fieldName: 'parties',
      component: markRaw(CaseParties),
      modelPropName: 'value',
      hideLabel: true,
      defaultValue: [],
      componentProps: { criminal: type.value === 'criminal' },
    },
    {
      fieldName: 'remark',
      component: 'Textarea',
      label: '案件概述',
      labelClass: 'self-start',
      componentProps: { maxlength: 1000, rows: 3, showCount: true },
    },
  );
  return items;
}
const [Drawer, drawer] = useVbenDrawer({
  zIndex: props.zIndex,
  class: 'w-full md:w-[50vw]! md:max-w-none!',
  confirmText: '保存草稿',
  closeOnClickModal: true,
  onOpened: initialize,
  onConfirm: save,
  onOpenChange: (open) => {
    if (!open) {
      invocation++;
      ready.value = false;
      // 按状态变化刷新原详情，避免依赖关闭动画是否触发结束事件。
      emit('closed');
    }
  },
});
async function initialize() {
  const current = ++invocation;
  ready.value = false;
  failed.value = false;
  drawer.setState({ loading: true });
  try {
    const category =
      type.value === 'non_litigation' ? 'non_litigation_project' : type.value;
    const [dep, nodes] = await Promise.all([
      listPickerDeparts(),
      category === 'legal_adviser' || category === 'bid_entry'
        ? Promise.resolve([])
        : listCauses(category as Cause['causeCategory']),
    ]);
    if (current !== invocation) return;
    departments.value = dep;
    causes.value = nodes;
    const fields = schema();
    formApi.setState({ schema: fields });
    await nextTick();
    if (current !== invocation) return;
    const detail = prior.value;
    const record = detail?.record;
    const values = Object.fromEntries(
      fields.map(({ fieldName }) => [fieldName, record?.[fieldName as keyof CaseFields]]),
    );
    await formApi.resetForm(
      {
        values: {
          ...values,
          sourceType: record?.sourceType ?? 'personal',
          members: detail?.members.map((member) => ({ ...member })) ?? [],
          parties: detail?.parties.map((party) => ({ ...party })) ?? [],
        },
      },
      { force: true },
    );
    if (type.value !== 'non_litigation' && type.value !== 'bid_entry') {
      await formApi.setFieldValue(
        'caseTitle',
        generateCaseTitle(type.value, await formApi.getValues(), causes.value),
      );
    }
    if (current !== invocation) return;
    ready.value = true;
  } catch {
    if (current === invocation) failed.value = true;
  } finally {
    if (current === invocation) drawer.setState({ loading: false });
  }
}
function open(caseType: CaseType, detail?: CaseDetail) {
  prior.value = detail;
  type.value = caseType;
  ready.value = false;
  drawer
    .setState({ title: (detail ? '编辑' : '新增') + caseTypes[caseType] })
    .open();
}
async function save() {
  if (!ready.value || saving.value) return;
  saving.value = true;
  drawer.lock();
  try {
    if (!(await formApi.validate()).valid) return;
    const values = await formApi.getValues();
    delete values.caseSerialNo;
    delete values.caseNo;
    const partyValues = (values.parties ?? []) as Party[];
    if (!partyValues.some((party) => party.relationType === 'entrusting')) {
      return message.warning('请至少添加一名委托人');
    }
    if (!partyValues.some((party) => party.relationType === 'relative_opponent')) {
      return message.warning('请至少添加一名利益相对方');
    }
    if (
      type.value === 'criminal' &&
      !partyValues.some((party) => party.relationType === 'criminal_suspect')
    ) {
      return message.warning('请至少添加一名犯罪嫌疑人');
    }
    const caseTitle = generateCaseTitle(type.value, values, causes.value);
    if (!caseTitle) {
      return message.warning(
        type.value === 'non_litigation' || type.value === 'bid_entry'
          ? '请填写项目名称'
          : type.value === 'criminal'
            ? '请完善委托人、利益相对方、犯罪嫌疑人和案由后生成案件名称'
            : '请完善委托人、利益相对方和案由后生成案件名称',
      );
    }
    if (caseTitle.length > 200) {
      return message.warning('自动生成的案件名称超过200个字符');
    }
    values.caseTitle = caseTitle;
    const { members, parties, ...fields } = cleanFormPayload<CaseFields & {
      members: Member[];
      parties: Party[];
    }>(values);
    if (fields.sourceType === 'personal') {
      delete fields.sourceDepartId;
      delete fields.marketDepartId;
    }
    // 后端草稿更新会覆盖这两个字段，因此保留已有值，避免隐藏字段被编辑时清空。
    fields.bidStatus = prior.value?.record.bidStatus ?? null;
    fields.internalProject = prior.value?.record.internalProject ?? null;
    const detail = await saveCase({
      ...fields,
      caseType: type.value,
      id: prior.value?.record.id,
      revision: prior.value?.record.revision,
      members: members
        .filter(
          (m) =>
            m.relationType !== 'source_provider' ||
            fields.sourceType === 'public',
        )
        .map(({ userId, relationType }) => ({ userId, relationType })),
      parties: parties.map(({ maskedIdNo, maskedCreditCode, ...party }) =>
        cleanFormPayload<Party>(party),
      ),
    });
    message.success('草稿已保存');
    drawer.close();
    emit('saved', detail);
  } finally {
    drawer.unlock();
    saving.value = false;
  }
}
defineExpose({ open });
</script>
<template>
  <Drawer>
    <div v-show="ready" class="case-form mx-auto w-full max-w-[660px] px-1 py-4 sm:px-5 sm:py-7">
      <Form />
    </div>
    <Alert v-if="failed" type="error" message="表单选项加载失败" show-icon>
      <template #action>
        <Button size="small" @click="initialize">重试</Button>
      </template>
    </Alert>
  </Drawer>
</template>

<style scoped>
/* 与人员、当事人的自定义行标签一致，避免默认 text-sm 将字段标签缩小。 */
.case-form :deep(.case-form-label) {
  font-size: inherit;
}
.case-form :deep(.case-criminal-types) {
  display: inline-flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
  width: auto;
}
@media (max-width: 639px) {
  .case-form :deep(.case-form-item) {
    flex-direction: column;
    align-items: stretch;
  }
  .case-form :deep(.case-form-label) {
    width: auto;
    justify-content: flex-start;
    margin: 0 0 4px;
  }
}
</style>
