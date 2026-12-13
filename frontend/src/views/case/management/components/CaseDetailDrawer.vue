<script setup lang="ts">
import type { CaseContractDetail, CaseContractApplicationOptions } from '#/api/case/contract';
import type { CaseApplicationType } from '#/api/case/application';
import type { CaseFinanceTransactionType } from '#/api/case/finance';
import type { CaseTodoOpenPayload } from '#/api/case/todo';
import type {
  CaseDetail,
  CaseFile,
  CaseIntakeDetail,
  CaseLifecycleAction,
  CaseLifecycleDetail,
  History,
  Member,
} from '#/api/case/management';
import { computed, nextTick, ref, watch } from 'vue';
import { isCaseFinanceTransactionType } from '#/api/case/todo';
import { DeleteOutlined } from '@ant-design/icons-vue';
import { useVbenDrawer } from '@vben/common-ui';
import { useUserStore } from '@vben/stores';
import {
  Alert,
  Button,
  Modal,
  Popconfirm,
  TabPane,
  Tabs,
  message,
} from 'ant-design-vue';
import { getCaseContracts, getCaseContractApplicationOptions } from '#/api/case/contract';
import { getCaseFinance } from '#/api/case/finance';
import {
  changeMembers,
  deleteCase,
  executeCaseLifecycleAction,
  getCase,
  getCaseIntake,
  getCaseLifecycle,
  listCaseFiles,
  listHistory,
} from '#/api/case/management';
import { useCaseDetailTables } from '../hooks/useCaseDetailTables';
import { closureMaterialSections } from '../constants';
import { hasCaseIntakeApproval, hasSavedCaseIntake } from '../hooks/useCaseWorkbenchStage';
import CaseClosurePanel from './CaseClosurePanel.vue';
import CaseApplicationReviewDrawer from './CaseApplicationReviewDrawer.vue';
import CaseContractApplicationsDrawer from './CaseContractApplicationsDrawer.vue';
import CaseContractApplyModal from './CaseContractApplyModal.vue';
import CaseContractPanel from './CaseContractPanel.vue';
import CaseClosureReviewModal from './CaseClosureReviewModal.vue';
import CaseDataSection from './CaseDataSection.vue';
import CaseFinancePanel from './CaseFinancePanel.vue';
import type { CaseFinanceNavigationCounts } from './CaseFinancePanel.vue';
import CaseInvoiceApplyModal from './CaseInvoiceApplyModal.vue';
import CaseLetterApplyDrawer from './CaseLetterApplyDrawer.vue';
import CaseLetterPanel from './CaseLetterPanel.vue';
import CaseFormDrawer from './CaseFormDrawer.vue';
import CaseIntakeDrawer from './CaseIntakeDrawer.vue';
import CaseIntakeReviewModal from './CaseIntakeReviewModal.vue';
import CaseLifecycleHeader from './CaseLifecycleHeader.vue';
import CaseMembers from './CaseMembers.vue';
import CaseOpinionSection from './CaseOpinionSection.vue';
import CaseOverview from './CaseOverview.vue';
import CasePrintPreview from './CasePrintPreview.vue';
import CaseRelatedTable from './CaseRelatedTable.vue';
import CaseSectionNav, { type CaseSectionNavItem } from './CaseSectionNav.vue';
import CaseWorkRecordPanel from './CaseWorkRecordPanel.vue';

type WorkbenchTab = 'case' | 'finance' | 'closing';

const props = defineProps<{ canEdit: boolean; canManage: boolean }>();
const emit = defineEmits<{ changed: []; closed: [] }>();
const userStore = useUserStore();
const id = ref('');
const detail = ref<CaseDetail>();
const intake = ref<CaseIntakeDetail>();
const lifecycle = ref<CaseLifecycleDetail>();
const contracts = ref<CaseContractDetail>();
const contractOptions = ref<CaseContractApplicationOptions>();
const files = ref<CaseFile[]>([]);
const history = ref<History[]>([]);
const tab = ref<WorkbenchTab>('case');
const targetReceipt = ref<string>();
const caseScrollContainer = ref<HTMLElement>();
const financeScrollContainer = ref<HTMLElement>();
const closingScrollContainer = ref<HTMLElement>();
let pendingRecord: {
  type: CaseApplicationType | CaseFinanceTransactionType;
  id: string;
  legacyFinance?: boolean;
} | undefined;
let initialTab: WorkbenchTab = 'case';
const activeSections = ref<Record<WorkbenchTab, string>>({
  case: 'case-detail',
  finance: 'finance-detail',
  closing: 'closure-contracts',
});
const failed = ref(false);
const lifecycleFailed = ref(false);
const intakeFailed = ref(false);
const financeStatisticsVisible = ref(false);
const financeNavigationCounts = ref<CaseFinanceNavigationCounts>({
  invoices: 0,
  transactions: 0,
  receipts: 0,
  refunds: 0,
  invoiceVoids: 0,
  invoiceRefunds: 0,
});
const filesFailed = ref(false);
const historyFailed = ref(false);
const contractsFailed = ref(false);
const loading = ref(false);
const busy = ref(false);
const confirmingSubmission = ref(false);
const editingMembers = ref(false);
const workRecordOpened = ref(false);
const members = ref<Member[]>([]);
const letterCount = ref(0);
const workRecordCount = ref(0);
const editDrawer = ref<InstanceType<typeof CaseFormDrawer>>();
const reviewModal = ref<InstanceType<typeof CaseIntakeReviewModal>>();
const closureReviewModal = ref<InstanceType<typeof CaseClosureReviewModal>>();
const invoiceApplyModal = ref<InstanceType<typeof CaseInvoiceApplyModal>>();
const contractPanel = ref<InstanceType<typeof CaseContractPanel>>();
const contractApplyModal = ref<InstanceType<typeof CaseContractApplyModal>>();
const applicationReview = ref<InstanceType<typeof CaseApplicationReviewDrawer>>();
const contractApplications = ref<InstanceType<typeof CaseContractApplicationsDrawer>>();
const letterApplyDrawer = ref<InstanceType<typeof CaseLetterApplyDrawer>>();
const letterPanel = ref<InstanceType<typeof CaseLetterPanel>>();
const printPreview = ref<InstanceType<typeof CasePrintPreview>>();
const financePanel = ref<InstanceType<typeof CaseFinancePanel>>();
const isOpen = ref(false);
let token = 0;
const row = computed(() => detail.value?.record);
const leadLawyerName = computed(() => {
  const lead = detail.value?.members.find((member) => member.relationType === 'lead_lawyer');
  return lead?.userName || lead?.userId || '主办律师';
});
const isLeadLawyer = computed(() => {
  const currentUserId = userStore.userInfo?.userId;
  return !!currentUserId && detail.value?.members.some(
    (member) => member.relationType === 'lead_lawyer' && member.userId === currentUserId,
  ) === true;
});
const financePayerName = computed(() => detail.value?.parties.find((party) => party.relationType === 'entrusting')?.partyName ?? '');
const readOnly = computed(() => ['close_finance_pending', 'closed_unarchived', 'archive_pending', 'archived'].includes(row.value?.caseStatus || ''));
const intakeApproved = computed(() => hasCaseIntakeApproval(detail.value, lifecycle.value));
const intakeSaved = computed(() => !intakeFailed.value && hasSavedCaseIntake(detail.value, intake.value));
const headerLifecycle = computed(() => lifecycle.value && ({
  ...lifecycle.value,
  actions: [
    ...(!readOnly.value && contractOptions.value?.canApply ? [{ actionCode: 'contract_apply', title: '申请合同', enabled: !contractsFailed.value }] : []),
    ...lifecycle.value.actions.filter((action) => !['contract_apply', 'closure_apply'].includes(action.actionCode)),
  ].filter((action) => !readOnly.value || action.actionCode === 'case_export'
    || (action.actionCode === 'archive_submit' && ['closed_unarchived', 'close_finance_pending', 'archive_pending'].includes(row.value?.caseStatus || '')))
    .filter((action) => (isLeadLawyer.value && action.actionCode !== 'receipt_record')
      || action.actionCode === 'case_export')
    .map((action) => ({
    ...action,
    enabled: action.enabled && !loading.value
      && (action.actionCode !== 'intake_submit' || intakeSaved.value)
      && (action.actionCode !== 'case_export' || !intakeFailed.value),
  })),
}));
const { partyRows, partyColumns, logRows, logColumns } =
  useCaseDetailTables(detail, history, lifecycle);
const draft = computed(
  () =>
    props.canEdit && isLeadLawyer.value &&
    ['draft', 'intake_rejected'].includes(row.value?.caseStatus || '') &&
    lifecycle.value?.actions.some((action) => action.actionCode === 'edit_draft'),
);
const canAdjust = computed(
  () => !readOnly.value && isLeadLawyer.value && (props.canEdit || props.canManage)
    && ['processing', 'contract_effective'].includes(row.value?.caseStatus || ''),
);
const caseNavItems = computed<CaseSectionNavItem[]>(() => [
  { key: 'case-detail', label: '案件基本信息' },
  ...(intakeApproved.value ? [
    { key: 'case-formal-contracts', label: '正式合同', count: contracts.value?.formalContracts.length ?? 0 },
    { key: 'case-letters', label: '函件', count: letterCount.value },
  ] : []),
  { key: 'case-parties', label: '当事人', count: detail.value?.parties.length || 0 },
  { key: 'case-risk-opinion', label: '风控意见', count: lifecycle.value?.riskOpinion ? 1 : 0 },
  { key: 'case-finance-opinion', label: '财务意见', count: lifecycle.value?.financeOpinion ? 1 : 0 },
  { key: 'case-work-records', label: '办案记录', count: workRecordCount.value },
  ...(lifecycle.value?.canViewOperationLog ? [{ key: 'case-log', label: '案件日志', count: logRows.value.length }] : []),
]);
const financeNavItems = computed<CaseSectionNavItem[]>(() => [
  { key: 'finance-detail', label: '财务详情' },
  { key: 'finance-invoices', label: '发票', count: financeNavigationCounts.value.invoices },
  ...(financeStatisticsVisible.value ? [{
    key: 'finance-transactions',
    label: '收支明细',
    count: financeNavigationCounts.value.transactions,
    children: [
      { key: 'finance-receipts', label: '收费', count: financeNavigationCounts.value.receipts },
      { key: 'finance-refunds', label: '退费', count: financeNavigationCounts.value.refunds },
      { key: 'finance-invoice-voids', label: '退票', count: financeNavigationCounts.value.invoiceVoids },
      { key: 'finance-invoice-refunds', label: '退票退费', count: financeNavigationCounts.value.invoiceRefunds },
    ],
  }] : []),
]);
const closingNavItems = computed<CaseSectionNavItem[]>(() => [
  {
    key: 'closure-contracts',
    label: '结案主要材料',
    count: (contracts.value?.formalContracts ?? []).filter((file) => ['approved', 'effective', 'terminated'].includes(file.contractStatus)).length,
  },
  ...closureMaterialSections.map((section) => ({
    key: section.id,
    label: section.title,
    count: files.value.filter((file) => file.bizPurpose === section.purpose).length,
  })),
  { key: 'closure-lawyer-insight', label: '律师心得', count: lifecycle.value?.lawyerInsight?.trim() ? 1 : 0 },
]);
const [Drawer, drawer] = useVbenDrawer({
  zIndex: 1000,
  class: 'w-full md:w-[88vw]! md:max-w-none!',
  headerClass: 'shrink-0 px-4! py-4! sm:px-6! [&>div:first-child]:min-w-0 [&>div:last-child]:shrink-0',
  contentClass: 'flex min-h-0 flex-col overflow-hidden! bg-muted/40 px-4 py-3 sm:px-6',
  footerClass: 'px-4 py-3 sm:px-6',
  showCancelButton: false,
  showConfirmButton: false,
  title: '案件详情工作台',
  closeOnClickModal: true,
  onBeforeClose: () => !workRecordOpened.value,
  onOpenChange: (open) => {
    isOpen.value = open;
    if (!open) {
      token++;
      editingMembers.value = false;
      emit('closed');
    }
  },
});
watch(intakeApproved, (approved) => {
  if (!approved) {
    tab.value = 'case';
    if (['case-formal-contracts', 'case-letters'].includes(activeSections.value.case)) {
      activeSections.value.case = 'case-detail';
    }
  }
});
watch(tab, async () => {
  await nextTick();
  requestAnimationFrame(syncVisibleSection);
}, { flush: 'post' });

async function load() {
  const sequence = ++token;
  loading.value = true;
  failed.value = false;
  lifecycleFailed.value = false;
  intakeFailed.value = false;
  filesFailed.value = false;
  historyFailed.value = false;
  contractsFailed.value = false;
  const results = await Promise.allSettled([
    getCase(id.value),
    getCaseIntake(id.value),
    getCaseLifecycle(id.value),
    listCaseFiles(id.value),
    getCaseContracts(id.value),
    getCaseContractApplicationOptions(id.value),
  ]);
  if (sequence !== token) return;
  const [caseResult, intakeResult, lifecycleResult, filesResult, contractsResult, contractOptionsResult] = results;
  if (caseResult.status === 'rejected') {
    detail.value = undefined;
    failed.value = true;
  } else {
    detail.value = caseResult.value;
  }
  if (intakeResult.status === 'fulfilled') intake.value = intakeResult.value;
  else { intake.value = undefined; intakeFailed.value = true; }
  if (lifecycleResult.status === 'fulfilled') lifecycle.value = lifecycleResult.value;
  else { lifecycle.value = undefined; lifecycleFailed.value = true; }
  if (lifecycle.value?.canViewOperationLog) {
    try {
      history.value = await listHistory(id.value);
    } catch {
      if (sequence === token) historyFailed.value = true;
    }
  } else {
    history.value = [];
  }
  if (sequence !== token) return;
  if (filesResult.status === 'fulfilled') files.value = filesResult.value;
  else filesFailed.value = true;
  if (contractsResult.status === 'fulfilled') contracts.value = contractsResult.value;
  else { contracts.value = undefined; contractsFailed.value = true; }
  contractOptions.value = contractOptionsResult.status === 'fulfilled' ? contractOptionsResult.value : undefined;
  loading.value = false;
  if (initialTab === 'finance' && intakeApproved.value) tab.value = initialTab;
  initialTab = 'case';
  drawer.setState({ loading: false });
  await nextTick();
  requestAnimationFrame(syncVisibleSection);
  if (pendingRecord && row.value) {
    const target = pendingRecord;
    pendingRecord = undefined;
    await openApplication(target.type, target.id, target.legacyFinance);
  }
}
function open(caseId: string, options?: Omit<CaseTodoOpenPayload, 'caseId'>) {
  id.value = caseId;
  const financeRequestType = isCaseFinanceTransactionType(options?.requestType)
    ? options.requestType
    : undefined;
  initialTab = options?.finance || options?.requestType === 'invoice' || financeRequestType ? 'finance' : 'case';
  targetReceipt.value = options?.receiptId
    ?? (options?.requestType === 'receipt' ? options.requestId : undefined);
  pendingRecord = financeRequestType && options?.requestId
    ? { type: financeRequestType, id: options.requestId }
    : options?.requestType && options.requestId
      ? { type: options.requestType, id: options.requestId }
      : options?.receiptId
        ? { type: 'receipt', id: options.receiptId, legacyFinance: true }
        : undefined;
  detail.value = undefined;
  intake.value = undefined;
  lifecycle.value = undefined;
  contracts.value = undefined;
  contractOptions.value = undefined;
  files.value = [];
  history.value = [];
  workRecordOpened.value = false;
  tab.value = 'case';
  activeSections.value = { case: 'case-detail', finance: 'finance-detail', closing: 'closure-contracts' };
  financeStatisticsVisible.value = false;
  financeNavigationCounts.value = {
    invoices: 0,
    transactions: 0,
    receipts: 0,
    refunds: 0,
    invoiceVoids: 0,
    invoiceRefunds: 0,
  };
  letterCount.value = 0;
  workRecordCount.value = 0;
  drawer.open();
  drawer.setState({ loading: true });
  void load();
}
async function selectSection(section: WorkbenchTab, key: string) {
  const sequence = token;
  activeSections.value[section] = key;
  await nextTick();
  requestAnimationFrame(() => {
    if (sequence !== token || section !== tab.value) return;
    const container = section === 'case'
      ? caseScrollContainer.value
      : section === 'finance'
        ? financeScrollContainer.value
        : closingScrollContainer.value;
    const target = container?.querySelector<HTMLElement>(`[id="${key}"]`);
    if (!target || !container) return;
    // 只移动右侧内容，避免锚点定位连带滚动抽屉外层和固定导航。
    const top = target.getBoundingClientRect().top - container.getBoundingClientRect().top
      + container.scrollTop;
    container.scrollTo({ top, behavior: 'smooth' });
  });
}
function navigationKeys(items: CaseSectionNavItem[]): string[] {
  return items.flatMap((item) => item.children?.length ? navigationKeys(item.children) : [item.key]);
}
function syncSectionNavigation(sectionType: WorkbenchTab, container: HTMLElement | undefined, items: CaseSectionNavItem[]) {
  if (!container || sectionType !== tab.value || container.clientHeight === 0) return;
  const containerTop = container.getBoundingClientRect().top;
  const maxScrollTop = container.scrollHeight - container.clientHeight;
  const isAtBottom = maxScrollTop > 0 && container.scrollTop >= maxScrollTop - 1;
  const sectionKeys = navigationKeys(items);
  let currentKey: string | undefined;
  for (const key of sectionKeys) {
    const target = container.querySelector<HTMLElement>(`[id="${key}"]`);
    if (!target) continue;
    // 底部短栏目无法滚至容器顶部，触底时仍应定位到最后一个实际栏目。
    if (!isAtBottom && currentKey && target.getBoundingClientRect().top > containerTop + 36) break;
    currentKey = key;
  }
  if (currentKey) activeSections.value[sectionType] = currentKey;
}
function syncCaseSection() { syncSectionNavigation('case', caseScrollContainer.value, caseNavItems.value); }
function syncFinanceSection() { syncSectionNavigation('finance', financeScrollContainer.value, financeNavItems.value); }
function syncClosingSection() { syncSectionNavigation('closing', closingScrollContainer.value, closingNavItems.value); }
function syncVisibleSection() {
  if (tab.value === 'case') syncCaseSection();
  else if (tab.value === 'finance') syncFinanceSection();
  else syncClosingSection();
}
function handleFinanceScope(canViewTotals: boolean, counts: CaseFinanceNavigationCounts) {
  financeStatisticsVisible.value = canViewTotals;
  financeNavigationCounts.value = counts;
  if (!canViewTotals && !['finance-detail', 'finance-invoices'].includes(activeSections.value.finance)) {
    activeSections.value.finance = 'finance-detail';
  }
}
function edit() {
  if (!detail.value || !draft.value) return;
  editDrawer.value?.open(detail.value.record.caseType, detail.value);
}
function handleEditorClosed() {
  if (isOpen.value) void load();
}
async function reloadAfterChange() {
  emit('changed');
  await load();
  await financePanel.value?.load();
  await letterPanel.value?.load();
  await contractApplications.value?.load();
}
async function openApplication(
  type: CaseApplicationType | CaseFinanceTransactionType,
  recordId: string,
  legacyFinance = false,
) {
  if (!row.value) return;
  const finance = type === 'invoice' || isCaseFinanceTransactionType(type);
  tab.value = finance ? 'finance' : 'case';
  await nextTick();
  const financeSection = type === 'refund' ? 'finance-refunds'
    : type === 'invoice_void' ? 'finance-invoice-voids'
      : type === 'invoice_refund' ? 'finance-invoice-refunds' : 'finance-receipts';
  selectSection(finance ? 'finance' : 'case', type === 'invoice' ? 'finance-invoices'
    : isCaseFinanceTransactionType(type) ? legacyFinance ? 'finance-detail' : financeSection
      : type === 'letter' ? 'case-letters' : 'case-formal-contracts');
  applicationReview.value?.open(type, recordId, {
    caseId: row.value.id, caseTitle: row.value.caseTitle, readOnly: readOnly.value, legacyFinance,
  });
}
function handleContractBusy(value: boolean) {
  busy.value = value;
  if (value) drawer.lock();
  else drawer.unlock();
}
async function handleAction(action: CaseLifecycleAction) {
  if (busy.value || confirmingSubmission.value || loading.value || !action.enabled || !row.value || !lifecycle.value) return;
  if (readOnly.value && action.actionCode !== 'case_export'
      && !(action.actionCode === 'archive_submit' && ['closed_unarchived', 'close_finance_pending', 'archive_pending'].includes(row.value.caseStatus))) return;
  if (action.actionCode === 'intake_submit' && !intakeSaved.value) {
    message.warning('请先保存完整的收案资料');
    return;
  }
  if (action.actionCode === 'contract_submit') {
    contractPanel.value?.openSubmission();
    return;
  }
  if (['intake_submit', 'closure_submit', 'archive_submit'].includes(action.actionCode)) {
    confirmingSubmission.value = true;
    let confirmed = false;
    const confirmationMessage: Record<string, string> = {
      intake_submit: '确认提交风控审核吗？提交后成案审核完成，风控主管将收到合同审核待办。',
      closure_submit: '确认提交结案审核并发送给风控待办吗？',
      archive_submit: '确认提交卷宗归档吗？',
    };
    try {
      confirmed = await new Promise<boolean>((resolve) => {
        Modal.confirm({
          title: '确认提交',
          content: confirmationMessage[action.actionCode] || `确认${action.title}吗？`,
          okText: '确认提交',
          cancelText: '取消',
          zIndex: 1100,
          onOk: () => resolve(true),
          onCancel: () => resolve(false),
        });
      });
    } finally {
      confirmingSubmission.value = false;
    }
    if (!confirmed) return;
  }
  if (action.actionCode === 'edit_draft') {
    edit();
    return;
  }
  if (action.actionCode === 'intake_collect') {
    openIntake();
    return;
  }
  if (action.actionCode === 'contract_apply') {
    contractApplyModal.value?.open(row.value.id);
    return;
  }
  if (action.actionCode === 'letter_apply') {
    letterApplyDrawer.value?.open(row.value.id);
    return;
  }
  if (action.actionCode === 'invoice_apply') {
    invoiceApplyModal.value?.open();
    return;
  }
  if (action.actionCode === 'receipt_record') {
    await financePanel.value?.openReceipt();
    return;
  }
  const printDetail = detail.value;
  const printIntake = intake.value;
  busy.value = true;
  drawer.lock();
  try {
    const finance = action.actionCode === 'case_export' && intakeApproved.value
      ? await getCaseFinance(row.value.id)
      : undefined;
    const updated = await executeCaseLifecycleAction({
      caseId: row.value.id,
      revision: lifecycle.value.revision,
      actionCode: action.actionCode,
      idempotencyKey: `${row.value.id}:${action.actionCode}:${lifecycle.value.revision}`,
    });
    if (action.actionCode === 'case_export' && printDetail) {
      lifecycle.value = updated;
      printPreview.value?.open({ detail: printDetail, intake: printIntake, lifecycle: updated, finance });
      return;
    }
    message.success(`${action.title}已完成`);
    await reloadAfterChange();
  } finally {
    drawer.unlock();
    busy.value = false;
  }
}
async function handleDelete() {
  if (busy.value || !row.value) return;
  busy.value = true;
  drawer.lock();
  try {
    await deleteCase({ id: row.value.id, revision: row.value.revision });
    message.success('草稿已删除');
    drawer.close();
    emit('changed');
  } finally {
    drawer.unlock();
    busy.value = false;
  }
}
function adjust() {
  members.value = (detail.value?.members || []).map((member) => ({ ...member }));
  editingMembers.value = true;
}
async function saveMembers() {
  if (busy.value || !row.value) return;
  busy.value = true;
  try {
    await changeMembers({ id: row.value.id, revision: row.value.revision }, members.value);
    editingMembers.value = false;
    message.success('案件人员已更新');
    await reloadAfterChange();
  } finally {
    busy.value = false;
  }
}
const intakeDrawer = ref<InstanceType<typeof CaseIntakeDrawer>>();
function openIntake() {
  if (row.value) intakeDrawer.value?.open({ id: row.value.id, revision: row.value.revision });
}
defineExpose({ open });
</script>

<template>
  <Drawer :footer="false">
    <template #title>案件详情工作台</template>
    <div v-if="failed" class="space-y-4">
      <Alert type="error" message="案件详情加载失败" show-icon>
        <template #action><Button type="primary" ghost @click="load">重试</Button></template>
      </Alert>
    </div>
    <template v-else-if="row && detail">
      <CaseLifecycleHeader
        :record="row"
        :lifecycle="headerLifecycle"
        :loading="loading"
        :busy="busy || confirmingSubmission"
        @action="handleAction"
      >
        <template #after-invoice-apply>
          <Button v-if="canAdjust" type="primary" ghost :disabled="busy" @click="adjust">调整参与人员</Button>
        </template>
        <template #actions>
          <Button
          v-if="!readOnly && contracts?.canSubmit" type="primary"
            :disabled="busy || loading || contractsFailed"
            @click="contractPanel?.openSubmission()"
          >{{ row.caseStatus === 'contract_rejected' ? '重新提交风控审核' : '提交风控审核' }}</Button>
          <Button
          v-if="!readOnly && (contracts?.canUploadFormal || contracts?.canApprove)" type="primary"
            :disabled="busy || loading || contractsFailed || !contracts?.canApprove"
            :title="!contracts?.canApprove ? '请先上传正式合同' : undefined"
            @click="contractPanel?.openApproval()"
          >合同审核通过</Button>
          <Button
            v-if="!readOnly && contracts?.canReject" type="primary" danger
            :disabled="busy || loading || contractsFailed"
            @click="contractPanel?.openRejection()"
          >合同审核退回</Button>
          <template v-if="!readOnly && lifecycle?.canReviewIntake">
            <Button type="primary" :disabled="busy || loading" @click="reviewModal?.open('approve')">审核通过</Button>
            <Button danger :disabled="busy || loading" @click="reviewModal?.open('reject')">审核退回</Button>
          </template>
          <template v-if="!readOnly && lifecycle?.canReviewClosure">
            <Button type="primary" :disabled="busy || loading" @click="closureReviewModal?.open('approve')">结案审核通过</Button>
            <Button danger :disabled="busy || loading" @click="closureReviewModal?.open('reject')">结案审核不通过</Button>
          </template>
          <Popconfirm v-if="draft" title="确认删除此草稿？" :disabled="busy" @confirm="handleDelete">
            <Button danger :disabled="busy">
              <template #icon><DeleteOutlined /></template>
              删除草稿
            </Button>
          </Popconfirm>
        </template>
      </CaseLifecycleHeader>
      <Alert
        v-if="lifecycleFailed"
        class="mt-3"
        type="warning"
        message="阶段状态加载失败，暂时无法显示操作按钮"
        show-icon
      >
        <template #action><Button type="primary" ghost @click="load">重试</Button></template>
      </Alert>
      <Tabs v-model:active-key="tab" class="workbench-tabs" :destroy-inactive-tab-pane="false">
        <TabPane key="case" tab="案件信息">
          <div class="workbench-layout">
            <CaseSectionNav :items="caseNavItems" :active-key="activeSections.case" @select="selectSection('case', $event)" />
            <div ref="caseScrollContainer" class="workbench-scroll section-stack" tabindex="0" role="region" aria-label="案件信息内容" @scroll.passive="syncCaseSection">
              <CaseDataSection id="case-detail" title="案件基本信息">
                <CaseOverview
                  :detail="detail" :intake="intake" :intake-loading="loading" :intake-failed="intakeFailed"
                  :show-intake-summary="!!(lifecycle?.canReviewIntake || contracts?.canUploadFormal || contracts?.canReject)"
                  @retry-intake="load"
                  @show-parties="selectSection('case', 'case-parties')"
                />
              </CaseDataSection>
              <CaseContractPanel
                v-if="intakeApproved" ref="contractPanel" :detail="contracts" :loading="loading" :disabled="busy" :read-only="readOnly"
                :error="contractsFailed ? '合同资料加载失败，请重试' : ''"
                :can-apply="!readOnly && !!contractOptions?.canApply"
                @retry="load" @changed="reloadAfterChange" @busy="handleContractBusy"
                @apply="contractApplyModal?.open(row.id, $event)"
                @applications="contractApplications?.open(row.id, $event)"
              />
              <CaseLetterPanel v-if="intakeApproved" ref="letterPanel" :case-id="row.id" :disabled="busy" :read-only="readOnly"
                @count="letterCount = $event" @view="openApplication('letter', $event)" />
              <CaseRelatedTable id="case-parties" title="当事人" :rows="partyRows" :columns="partyColumns" :min-width="980" />
              <CaseOpinionSection
                id="case-risk-opinion" title="风控意见" opinion-type="risk" :case-id="row.id"
                :revision="lifecycle?.revision ?? row.revision" :opinion="lifecycle?.riskOpinion"
                :can-edit="!readOnly && !!lifecycle?.canEditRiskOpinion" :loading="loading"
                :error="lifecycleFailed ? '风控意见加载失败，请重试' : ''" @retry="load" @saved="reloadAfterChange"
              />
              <CaseOpinionSection
                id="case-finance-opinion" title="财务意见" opinion-type="finance" :case-id="row.id"
                :revision="lifecycle?.revision ?? row.revision" :opinion="lifecycle?.financeOpinion"
                :can-edit="!readOnly && !!lifecycle?.canEditFinanceOpinion" :loading="loading"
                :error="lifecycleFailed ? '财务意见加载失败，请重试' : ''" @retry="load" @saved="reloadAfterChange"
              />
              <CaseWorkRecordPanel
                :case-id="row.id" :case-title="row.caseTitle" :disabled="busy || loading" :read-only="readOnly || !isLeadLawyer"
                @changed="reloadAfterChange" @busy="handleContractBusy" @opened="workRecordOpened = $event"
                @count="workRecordCount = $event"
              />
              <CaseRelatedTable
                v-if="lifecycle?.canViewOperationLog"
                id="case-log"
                title="案件日志"
                :rows="logRows"
                :columns="logColumns"
                :loading="loading"
                :error="historyFailed || lifecycleFailed ? '案件日志加载不完整，请重试' : ''"
                :min-width="1100"
                @retry="load"
              />
            </div>
          </div>
        </TabPane>
        <TabPane v-if="intakeApproved" key="finance" tab="财务信息" force-render>
          <div class="workbench-layout">
            <CaseSectionNav :items="financeNavItems" :active-key="activeSections.finance" @select="selectSection('finance', $event)" />
            <div ref="financeScrollContainer" class="workbench-scroll finance-workbench-scroll" tabindex="0" role="region" aria-label="财务信息内容" @scroll.passive="syncFinanceSection">
              <CaseFinancePanel ref="financePanel" :case-id="row.id" :case-title="row.caseTitle" :read-only="readOnly"
                :default-payer-name="financePayerName"
                :receipt-id="targetReceipt" @changed="reloadAfterChange" @busy="handleContractBusy"
                @scope="handleFinanceScope" @view="openApplication($event.type, $event.id)" />
            </div>
          </div>
        </TabPane>
        <TabPane v-if="intakeApproved" key="closing" tab="结案信息">
          <div class="workbench-layout">
            <CaseSectionNav :items="closingNavItems" :active-key="activeSections.closing" @select="selectSection('closing', $event)" />
            <div ref="closingScrollContainer" class="workbench-scroll" tabindex="0" role="region" aria-label="结案信息内容" @scroll.passive="syncClosingSection">
              <CaseClosurePanel :case-id="row.id" :revision="lifecycle?.revision ?? row.revision"
                :files="files" :formal-contracts="contracts?.formalContracts ?? []"
                :lawyer-insight="lifecycle?.lawyerInsight" :can-edit="!readOnly && isLeadLawyer && !!lifecycle?.canEditClosureMaterials"
                :loading="loading" :disabled="busy" :failed="filesFailed"
                :contracts-failed="contractsFailed" :lifecycle-failed="lifecycleFailed"
                @changed="reloadAfterChange" @busy="handleContractBusy" @retry="load" />
            </div>
          </div>
        </TabPane>
      </Tabs>
    </template>
    <div v-else-if="loading" class="loading-state"><span>正在加载案件工作台…</span></div>
    <CaseIntakeDrawer ref="intakeDrawer" @saved="reloadAfterChange" />
    <CaseIntakeReviewModal
      v-if="row && lifecycle" ref="reviewModal" :case-id="row.id" :revision="lifecycle.revision"
      :can-review="lifecycle.canReviewIntake" @saved="reloadAfterChange"
    />
    <CaseClosureReviewModal
      v-if="row && lifecycle" ref="closureReviewModal" :case-id="row.id" :revision="lifecycle.revision"
      :can-review="!readOnly && lifecycle.canReviewClosure" @saved="reloadAfterChange"
    />
    <CaseContractApplyModal ref="contractApplyModal" @saved="reloadAfterChange" @busy="handleContractBusy" />
    <CaseContractApplicationsDrawer ref="contractApplications" :read-only="readOnly" @view="openApplication('contract', $event)" />
    <CaseApplicationReviewDrawer ref="applicationReview" @saved="reloadAfterChange" @busy="handleContractBusy" />
    <CaseLetterApplyDrawer ref="letterApplyDrawer" @saved="reloadAfterChange" @busy="handleContractBusy" />
    <CasePrintPreview ref="printPreview" />
    <CaseInvoiceApplyModal
      v-if="row" ref="invoiceApplyModal" :case-id="row.id"
      @saved="reloadAfterChange" @busy="handleContractBusy"
    />
    <CaseFormDrawer ref="editDrawer" :z-index="1100" @saved="emit('changed')" @closed="handleEditorClosed" />
    <Modal v-model:open="editingMembers" title="调整案件参与人员" :confirm-loading="busy" :width="720" @ok="saveMembers">
      <CaseMembers v-model:value="members" :public-source="row?.sourceType === 'public'" :fixed-lead-lawyer-name="leadLawyerName" />
    </Modal>
  </Drawer>
</template>

<style scoped>
.workbench-tabs {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
  margin-top: 16px;
  overflow: hidden;
}
.workbench-tabs :deep(.ant-tabs-nav) {
  flex-shrink: 0;
  margin-bottom: 16px;
}
.workbench-tabs :deep(.ant-tabs-content-holder) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.workbench-tabs :deep(.ant-tabs-content),
.workbench-tabs :deep(.ant-tabs-tabpane) {
  height: 100%;
  min-height: 0;
}
.workbench-layout {
  display: grid;
  grid-template-columns: 156px minmax(0, 1fr);
  grid-template-rows: minmax(0, 1fr);
  gap: 16px;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}
.workbench-scroll {
  min-width: 0;
  min-height: 0;
  height: 100%;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-gutter: stable;
}
.finance-workbench-scroll { overflow-x: hidden; }
.workbench-scroll:focus-visible {
  outline: 2px solid hsl(var(--primary));
  outline-offset: -2px;
}
.section-stack { display: grid; align-content: start; gap: 16px; }
.loading-state { display: grid; min-height: 240px; place-items: center; color: hsl(var(--muted-foreground)); }
@media (max-width: 720px) {
  .workbench-layout { grid-template-columns: 112px minmax(0, 1fr); gap: 10px; }
}
@media (max-width: 480px) {
  .workbench-layout { grid-template-columns: 96px minmax(0, 1fr); gap: 8px; }
}
</style>
