<script setup lang="ts">
import type { Member, MemberRole } from '#/api/case/management';
import type { UserPickerChangePayload } from '#/components/user-picker';
import { computed } from 'vue';
import { Input } from 'ant-design-vue';
import { UserPicker } from '#/components/user-picker';
import { memberRoles, options } from '../constants';
import CaseFormRow from './CaseFormRow.vue';
const props = withDefaults(defineProps<{
  value?: Member[];
  publicSource: boolean;
  fixedLeadLawyerName?: string;
}>(), {
  value: () => [],
});
const emit = defineEmits<{ 'update:value': [Member[]] }>();
const roles = computed(() =>
  options(memberRoles).filter(
    (item) => item.value !== 'source_provider' || props.publicSource,
  ),
);
const selectedOptions = computed(() =>
  props.value.map((member) => ({
    id: member.userId,
    realname: member.userName,
  })),
);
function single(role: MemberRole) {
  return role === 'lead_lawyer' || role === 'business_manager';
}
function selection(role: MemberRole) {
  const ids = props.value
    .filter((item) => item.relationType === role)
    .map((item) => item.userId);
  return single(role) ? ids[0] : ids;
}
function update(role: MemberRole, { users }: UserPickerChangePayload) {
  emit('update:value', [
    ...props.value.filter((item) => item.relationType !== role),
    ...users.flatMap((user) =>
      user.id
        ? [
            {
              userId: user.id,
              userName: user.realname || user.username,
              relationType: role,
            },
          ]
        : [],
    ),
  ]);
}
</script>
<template>
  <div class="grid w-full gap-4">
    <CaseFormRow v-for="role in roles" :key="role.value" :label="role.label">
      <Input
        v-if="role.value === 'lead_lawyer' && fixedLeadLawyerName !== undefined"
        :value="fixedLeadLawyerName"
        disabled
      />
      <UserPicker
        v-else
        class="case-member-picker"
        :mode="single(role.value) ? 'single' : 'multiple'"
        :value="selection(role.value)"
        :placeholder="'选择' + role.label"
        :selected-options="selectedOptions"
        @change="(_, payload) => update(role.value, payload)"
      />
    </CaseFormRow>
  </div>
</template>
<style scoped>
/* 人员姓名已在输入框回显，案件表单无需再重复展示下方标签。 */
.case-member-picker :deep(.user-picker-tags) {
  display: none;
}
</style>
