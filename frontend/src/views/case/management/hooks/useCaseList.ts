import type { CasePage, CaseQuery } from '#/api/case/management';
import { onBeforeUnmount, reactive, ref, shallowRef, watch } from 'vue';
import { pageCases } from '#/api/case/management';

export function useCaseList(
  canView: Readonly<{ value: boolean }>,
  initialScope: CaseQuery['scope'] = 'all',
) {
  const query = reactive<CaseQuery>({
    pageNum: 1,
    pageSize: 20,
    scope: initialScope,
    sortBy: 'created',
    ascending: false,
  });
  const result = shallowRef<CasePage>({
    records: [],
    total: 0,
    typeCounts: {},
  });
  const loading = ref(false);
  const error = ref(false);
  let request = 0;
  function snapshot(values: Partial<CaseQuery>) {
    return Object.fromEntries(Object.entries(values).map(([key, value]) => [key,
      Array.isArray(value) ? [...value] : typeof value === 'string' ? value.trim() || undefined : value,
    ]));
  }
  async function load() {
    const current = ++request;
    if (!canView.value) {
      result.value = { records: [], total: 0, typeCounts: {} };
      loading.value = false;
      error.value = false;
      return;
    }
    loading.value = true;
    error.value = false;
    const requested = snapshot(query) as unknown as CaseQuery;
    try {
      const page = await pageCases(requested);
      if (current !== request) return;
      const last = Math.max(1, Math.ceil(page.total / requested.pageSize));
      if (requested.pageNum > last) {
        query.pageNum = last;
        void load();
        return;
      }
      result.value = page;
    } catch {
      if (current === request) error.value = true;
    } finally {
      if (current === request) loading.value = false;
    }
  }
  function filter(values: Partial<CaseQuery>) {
    Object.assign(query, snapshot(values), { pageNum: 1 });
    if ('sourceTypes' in values) query.sourceType = undefined;
    if ('caseStatuses' in values) query.caseStatus = undefined;
    void load();
  }
  function paginate(pageNum: number, pageSize: number) {
    Object.assign(query, {
      pageNum: pageSize === query.pageSize ? pageNum : 1,
      pageSize,
    });
    void load();
  }
  watch(() => canView.value, load, { immediate: true });
  onBeforeUnmount(() => {
    request++;
  });
  return { query, result, loading, error, load, filter, paginate };
}
