<script setup lang="ts">
import type { CaseTodoOpenPayload } from '#/api/case/todo';

import { computed, ref } from 'vue';
import { useRoute } from 'vue-router';

import { useAccess } from '@vben/access';
import { useUserStore } from '@vben/stores';

import { permissionCodes } from '#/constants/permissions';
import CaseDetailDrawer from '#/views/case/management/components/CaseDetailDrawer.vue';
import CaseRiskTodoPanel from '#/views/case/management/components/CaseRiskTodoPanel.vue';

const casePanelRef = ref<InstanceType<typeof CaseRiskTodoPanel>>();
const caseDetailDrawerRef = ref<InstanceType<typeof CaseDetailDrawer>>();
const { hasAccessByCodes, hasAccessByRoles } = useAccess();
const route = useRoute();
const user = useUserStore();
const done = computed(() => route.path === '/case-approval/done');
const canEditCase = computed(() => hasAccessByCodes([permissionCodes.case.edit]));
const canManageCase = computed(() => {
  const tenant = user.userInfo?.tenantId;
  const adminRole = tenant === '0' ? 'ADMIN' : `ADMIN_${tenant}`;
  return canEditCase.value && !!tenant && hasAccessByRoles([adminRole]);
});

function handleOpenCase({ caseId, ...options }: CaseTodoOpenPayload) {
  caseDetailDrawerRef.value?.open(caseId, options);
}
</script>

<template>
  <div class="case-approval-page">
    <CaseRiskTodoPanel
      :key="done ? 'done' : 'todo'"
      ref="casePanelRef"
      :done="done"
      @open="handleOpenCase"
    />
    <CaseDetailDrawer
      ref="caseDetailDrawerRef"
      :can-edit="canEditCase"
      :can-manage="canManageCase"
      @changed="casePanelRef?.load()"
    />
  </div>
</template>

<style scoped>
.case-approval-page {
  padding: 16px;
}
</style>
