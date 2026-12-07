import type { Ref } from 'vue';
import type { Cause, CauseCategory } from '#/api/case/management';

import { computed, ref, shallowRef, watch } from 'vue';

import { deleteCause, listCauses } from '#/api/case/management';
import {
  buildTreeFromFlat,
  buildTreeSelectOptions,
  collectExpandableKeys,
} from '#/composables/Tree/useTree';

export interface CatalogNode extends Cause {
  childCount: number;
  children?: CatalogNode[];
}

export function useCaseCatalog(
  category: Ref<CauseCategory>,
  canView: Ref<boolean>,
) {
  const rows = shallowRef<Cause[]>([]);
  const loading = ref(false);
  const deleting = ref(false);
  const failed = ref(false);
  const keyword = ref('');
  const status = ref<Cause['status']>();
  const browseKeys = ref<string[]>([]);
  const searchKeys = ref<string[]>();
  let generation = 0;

  const tree = computed(() => {
    const counts = new Map<string, number>();
    for (const { parentId } of rows.value)
      counts.set(parentId, (counts.get(parentId) ?? 0) + 1);
    return buildTreeFromFlat<CatalogNode>(
      rows.value.map((row) => ({
        ...row,
        childCount: counts.get(row.id) ?? 0,
      })),
    );
  });
  const parentOptions = computed(() =>
    buildTreeSelectOptions(tree.value, (n) => n.causeName),
  );
  const term = computed(() => keyword.value.trim().toLowerCase());
  const filtering = computed(() => Boolean(term.value || status.value));

  // 保留命中项及其祖先，让同名节点在搜索结果中仍能区分所属分支。
  const results = computed(() => {
    if (!filtering.value) return { tree: tree.value, count: rows.value.length };
    let count = 0;
    function visit(nodes: CatalogNode[]): CatalogNode[] {
      const kept: CatalogNode[] = [];
      for (const { children, ...node } of nodes) {
        const matches =
          (!status.value || node.status === status.value) &&
          (node.causeName.toLowerCase().includes(term.value) ||
            node.causeCode.toLowerCase().includes(term.value));
        const descendants = children ? visit(children) : [];
        if (matches) count++;
        if (descendants.length) kept.push({ ...node, children: descendants });
        else if (matches) kept.push(node);
      }
      return kept;
    }
    const filteredTree = visit(tree.value);
    return { tree: filteredTree, count };
  });
  const branchKeys = computed(() => collectExpandableKeys(results.value.tree));
  const expandedKeys = computed({
    get: () =>
      filtering.value
        ? (searchKeys.value ?? branchKeys.value)
        : browseKeys.value,
    set: (keys: string[]) => {
      if (filtering.value) searchKeys.value = keys;
      else browseKeys.value = keys;
    },
  });

  function clearFilters() {
    keyword.value = '';
    status.value = undefined;
  }

  watch(
    [term, status],
    () => {
      searchKeys.value = undefined;
    },
    { flush: 'sync' },
  );

  async function load(revealId?: string) {
    const current = ++generation;
    failed.value = false;
    loading.value = canView.value;
    if (!canView.value) return;
    try {
      const data = await listCauses(category.value);
      if (current !== generation) return;
      rows.value = data;
      if (revealId) {
        clearFilters();
        const byId = new Map(data.map((row) => [row.id, row]));
        const keys = new Set(browseKeys.value);
        let parent = byId.get(byId.get(revealId)?.parentId ?? '');
        while (parent) {
          keys.add(parent.id);
          parent = byId.get(parent.parentId);
        }
        browseKeys.value = [...keys];
      }
    } catch {
      if (current === generation) failed.value = true;
    } finally {
      if (current === generation) loading.value = false;
    }
  }

  async function remove(id: string) {
    if (deleting.value) return;
    deleting.value = true;
    try {
      await deleteCause(id);
      await load();
    } finally {
      deleting.value = false;
    }
  }

  watch(
    [category, canView],
    () => {
      clearFilters();
      browseKeys.value = [];
      rows.value = [];
      void load();
    },
    { immediate: true },
  );

  return {
    branchKeys,
    clearFilters,
    deleting,
    expandedKeys,
    failed,
    filtering,
    keyword,
    load,
    loading,
    parentOptions,
    remove,
    results,
    status,
    total: computed(() => rows.value.length),
  };
}
