<script setup lang="ts">
import type { VbenFormSchema } from '#/adapter/form';
import type { Cause, CauseCategory } from '#/api/case/management';
import type { StringTreeSelectOption } from '#/composables/Tree/useTree';

import { ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';
import { message } from 'ant-design-vue';

import { useVbenForm, z } from '#/adapter/form';
import { saveCause } from '#/api/case/management';
import { filterTreeSelectOptions } from '#/composables/Tree/useTree';

const props = defineProps<{
  category: CauseCategory;
  label: string;
  treeOptions: StringTreeSelectOption[];
}>();
const emit = defineEmits<{ saved: [string] }>();
type Fields = Pick<
  Cause,
  'causeCode' | 'causeName' | 'sortOrder' | 'status'
> & { parentId?: string };
const initial = ref<Fields>();
const id = ref<string>();
const saving = ref(false);

function schema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'parentId',
      label: '上级节点',
      component: 'TreeSelect',
      componentProps: {
        allowClear: true,
        showSearch: true,
        treeNodeFilterProp: 'label',
        placeholder: '根节点',
        treeData: filterTreeSelectOptions(props.treeOptions, id.value),
        fieldNames: { label: 'label', value: 'value', children: 'children' },
      },
    },
    {
      fieldName: 'causeCode',
      label: '编码',
      component: 'Input',
      componentProps: { maxlength: 64 },
      rules: z
        .string({ required_error: '请输入编码' })
        .trim()
        .min(1, '请输入编码')
        .max(64),
    },
    {
      fieldName: 'causeName',
      label: '名称',
      component: 'Input',
      componentProps: { maxlength: 200 },
      rules: z
        .string({ required_error: '请输入名称' })
        .trim()
        .min(1, '请输入名称')
        .max(200),
    },
    {
      fieldName: 'sortOrder',
      label: '排序',
      component: 'InputNumber',
      componentProps: { min: 0, precision: 0 },
      rules: z.number({ required_error: '请输入排序' }).int().nonnegative(),
    },
    {
      fieldName: 'status',
      label: '状态',
      component: 'RadioGroup',
      rules: 'selectRequired',
      componentProps: {
        class: 'w-auto',
        options: [
          { label: '启用', value: 'enabled' },
          { label: '停用', value: 'disabled' },
        ],
      },
    },
  ];
}

const [Form, form] = useVbenForm({
  layout: 'horizontal',
  showDefaultActions: false,
  scrollToFirstError: true,
  commonConfig: { labelWidth: 88, componentProps: { class: 'w-full' } },
  wrapperClass: 'grid-cols-1',
  schema: [],
});
const [Drawer, drawer] = useVbenDrawer({
  class: 'w-full sm:w-[760px]! sm:max-w-none!',
  confirmText: '保存',
  onConfirm: save,
  onOpened: async () => {
    await form.resetForm({ values: initial.value }, { force: true });
  },
});

function open(record?: Cause, parentId?: string) {
  id.value = record?.id;
  initial.value = {
    parentId: record
      ? record.parentId === '0'
        ? undefined
        : record.parentId
      : parentId,
    causeCode: record?.causeCode ?? '',
    causeName: record?.causeName ?? '',
    sortOrder: record?.sortOrder ?? 0,
    status: record?.status ?? 'enabled',
  };
  form.setState({ schema: schema() });
  const action = record ? '编辑' : parentId ? '新增下级' : '新增';
  drawer.setState({ title: action + props.label }).open();
}

async function save() {
  if (saving.value) return;
  saving.value = true;
  drawer.lock();
  try {
    if (!(await form.validate()).valid) return;
    const values = await form.getValues<Fields>();
    const node = await saveCause({
      ...values,
      parentId: values.parentId || '0',
      id: id.value,
      causeCategory: props.category,
    });
    message.success('保存成功');
    emit('saved', node.id);
    drawer.close();
  } finally {
    saving.value = false;
    drawer.unlock();
  }
}
defineExpose({ open });
</script>

<template>
  <Drawer><Form /></Drawer>
</template>
