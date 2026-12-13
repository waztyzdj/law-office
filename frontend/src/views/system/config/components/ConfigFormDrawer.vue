<script setup lang="ts">
import type { VbenFormSchema } from '#/adapter/form';
import type { SysConfigInfo } from '#/api/system/config';

import { nextTick, ref } from 'vue';

import { useVbenDrawer } from '@vben/common-ui';

import { message } from 'ant-design-vue';

import { cleanFormPayload, useVbenForm, z } from '#/adapter/form';
import { saveConfig } from '#/api/system/config';

interface DrawerPayload {
  mode: 'create' | 'edit';
  record?: SysConfigInfo;
}

const emit = defineEmits<{ success: [] }>();
const currentId = ref<string>();
const initialValues = ref<SysConfigInfo>({ configCode: '', configName: '', configValue: '' });
const hasSyncedValues = ref(false);
const submitting = ref(false);

function buildSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'configCode', label: '配置项编码', component: 'Input',
      defaultValue: initialValues.value.configCode,
      rules: z.string().trim().min(1, '请输入配置项编码').max(100, '配置项编码最多100个字符'),
      componentProps: { maxlength: 100, placeholder: '请输入配置项编码' },
    },
    {
      fieldName: 'configName', label: '配置项名称', component: 'Input',
      defaultValue: initialValues.value.configName,
      rules: z.string().trim().min(1, '请输入配置项名称').max(100, '配置项名称最多100个字符'),
      componentProps: { maxlength: 100, placeholder: '请输入配置项名称' },
    },
    {
      fieldName: 'configValue', label: '配置项值', component: 'Textarea',
      defaultValue: initialValues.value.configValue,
      rules: z.string().trim().min(1, '请输入配置项值').max(2000, '配置项值最多2000个字符'),
      componentProps: { maxlength: 2000, rows: 4, placeholder: '预留款比例填写0至1的小数，例如0.1表示10%，最多8位小数' },
    },
  ];
}

const [Form, formApi] = useVbenForm({
  commonConfig: { componentProps: { class: 'w-full' }, labelWidth: 100 },
  layout: 'horizontal', schema: buildSchema(), showDefaultActions: false,
});
const [Drawer, drawerApi] = useVbenDrawer({
  class: 'w-full sm:w-[760px]! sm:max-w-none!',
  contentClass: 'px-5 py-4', confirmText: '保存',
  onOpened: syncValues, onConfirm: handleSubmit,
});

async function syncValues() {
  if (!formApi.isMounted || hasSyncedValues.value) return;
  await formApi.resetForm();
  await formApi.setValues(initialValues.value);
  hasSyncedValues.value = true;
}

async function handleSubmit() {
  if (submitting.value) return;
  const { valid } = await formApi.validate();
  if (!valid) return;
  const values = await formApi.getValues<SysConfigInfo>();
  if (values.configCode.trim().toLowerCase() === 'retentionratio') {
    const ratioText = values.configValue.trim();
    const ratio = Number(ratioText);
    if (!/^\d+(?:\.\d+)?$/.test(ratioText) || !Number.isFinite(ratio) || ratio < 0 || ratio > 1) {
      message.warning('预留款比例须为0至1之间的小数，例如0.1表示10%');
      return;
    }
    if ((ratioText.split('.')[1] ?? '').replace(/0+$/, '').length > 8) {
      message.warning('预留款比例最多8位小数');
      return;
    }
  }
  submitting.value = true;
  drawerApi.lock();
  try {
    await saveConfig(cleanFormPayload<SysConfigInfo>(values, { id: currentId.value }));
    message.success('配置项已保存');
    emit('success');
    drawerApi.close();
  } finally {
    submitting.value = false;
    drawerApi.unlock();
  }
}

async function open(payload: DrawerPayload) {
  currentId.value = payload.record?.id;
  initialValues.value = payload.record
    ? { ...payload.record }
    : { configCode: '', configName: '', configValue: '' };
  hasSyncedValues.value = false;
  formApi.setState({ schema: buildSchema() });
  drawerApi.setState({ title: payload.mode === 'create' ? '新增配置项' : '编辑配置项' });
  if (formApi.isMounted) await syncValues();
  drawerApi.open();
  await nextTick();
  await syncValues();
}

defineExpose({ open });
</script>

<template>
  <Drawer><Form /></Drawer>
</template>
