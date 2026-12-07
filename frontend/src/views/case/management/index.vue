<script setup lang="ts">
import type { CaseQuery } from '#/api/case/management';

import { computed, nextTick, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { Empty } from 'ant-design-vue';
import { useAccess } from '@vben/access';
import { useUserStore } from '@vben/stores';
import { isCaseTodoRequestType } from '#/api/case/todo';
import { permissionCodes } from '#/constants/permissions';
import CaseList from './components/CaseList.vue';
import CaseFormDrawer from './components/CaseFormDrawer.vue';
import CaseDetailDrawer from './components/CaseDetailDrawer.vue';
import { useCaseList } from './hooks/useCaseList';
const { hasAccessByCodes, hasAccessByRoles } = useAccess();
const user = useUserStore();
const route = useRoute();
const router = useRouter();
const canEdit = computed(() => hasAccessByCodes([permissionCodes.case.edit]));
const canView = computed(() => canEdit.value || hasAccessByCodes([permissionCodes.case.view]));
const canManage = computed(() => {
  const tenant = user.userInfo?.tenantId;
  return canEdit.value && !!tenant && hasAccessByRoles([tenant === '0' ? 'ADMIN' : `ADMIN_${tenant}`]);
});
const form = ref<InstanceType<typeof CaseFormDrawer>>(),
  detail = ref<InstanceType<typeof CaseDetailDrawer>>();
const caseScopes: CaseQuery['scope'][] = [
  'all', 'mine', 'lead_lawyer', 'co_lawyer', 'legal_assistant', 'business_manager', 'public', 'history',
];
function resolveCaseScope(value: unknown): CaseQuery['scope'] {
  return caseScopes.find((scope) => scope === value) ?? 'all';
}
const { query, result, loading, error, load, filter, paginate } =
  useCaseList(canView, resolveCaseScope(route.query.scope));
watch(() => route.query.scope, (scope) => {
  const nextScope = resolveCaseScope(scope);
  if (query.scope !== nextScope) filter({ scope: nextScope });
});
function saved() {
  void load();
}
function handleDetailClosed() {
  if (!route.query.caseId) return;
  const {
    caseId: _caseId, tab: _tab, receiptId: _receiptId,
    requestType: _requestType, requestId: _requestId, ...query
  } = route.query;
  void router.replace({ path: route.path, query, hash: route.hash });
}
watch(
  () => [route.query.caseId, route.query.tab, route.query.receiptId,
    route.query.requestType, route.query.requestId, canView.value] as const,
  async ([caseId, tab, receiptId, requestType, requestId, allowed]) => {
    if (!allowed || typeof caseId !== 'string' || !caseId) return;
    await nextTick();
    detail.value?.open(caseId, {
      finance: tab === 'finance', receiptId: typeof receiptId === 'string' ? receiptId : undefined,
      requestType: isCaseTodoRequestType(requestType) ? requestType : undefined,
      requestId: typeof requestId === 'string' ? requestId : undefined,
    });
  },
  { immediate: true },
);
</script>
<template>
  <main class="p-2 sm:p-4">
    <CaseList
      v-if="canView"
      :query="query"
      :page="result"
      :loading="loading"
      :error="error"
      :can-create="canEdit"
      @filter="filter"
      @paginate="paginate"
      @retry="load"
      @open="(r) => detail?.open(r.id)"
      @create="(t) => form?.open(t)"
    />
    <Empty v-else description="当前账号没有案件访问权限" />
    <CaseFormDrawer ref="form" @saved="saved" />
    <CaseDetailDrawer
      ref="detail"
      :can-edit="canEdit"
      :can-manage="canManage"
      @changed="load"
      @closed="handleDetailClosed"
    />
  </main>
</template>
