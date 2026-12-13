<script setup lang="ts">
import type { TableColumnsType } from 'ant-design-vue';
import type { CaseFinanceDetail, CaseFinanceTransaction, CaseInvoiceAllocationPayment, CaseInvoiceRecord } from '#/api/case/finance';
import type { CaseFinanceTransactionType } from '#/api/case/finance';

import { computed, nextTick, ref, watch } from 'vue';
import { downloadFileFromBlob } from '@vben/utils';
import {
  Alert,
  Button,
  Checkbox,
  DatePicker,
  Form,
  FormItem,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Spin,
  Table,
  message,
} from 'ant-design-vue';
import { useUserStore } from '@vben/stores';

import {
  completeCaseReservePayment,
  deleteCaseFinanceTransaction,
  downloadCaseInvoice,
  getCaseFinance,
} from '#/api/case/finance';

import { feeMethods, invoiceAllocationRoles } from '../constants';
import CaseDataSection from './CaseDataSection.vue';
import CaseInvoiceIssueDrawer from './CaseInvoiceIssueDrawer.vue';
import CaseFinanceTransactionModal from './CaseFinanceTransactionModal.vue';

export interface CaseFinanceNavigationCounts {
  invoices: number;
  transactions: number;
  receipts: number;
  refunds: number;
  invoiceVoids: number;
  invoiceRefunds: number;
}

const props = defineProps<{ caseId: string; caseTitle: string; defaultPayerName?: string; receiptId?: string; readOnly?: boolean }>();
const emit = defineEmits<{
  changed: [];
  busy: [value: boolean];
  scope: [canViewFinancialTotals: boolean, counts: CaseFinanceNavigationCounts];
  view: [target: { type: 'invoice' | 'receipt'; id: string }];
}>();
const user = useUserStore();
const detail = ref<CaseFinanceDetail>();
const transactionModal = ref<InstanceType<typeof CaseFinanceTransactionModal>>();
const invoiceIssueDrawer = ref<InstanceType<typeof CaseInvoiceIssueDrawer>>();
const receiptSection = ref<HTMLElement>();
const reserveDialogOpen = ref(false);
const reserveSaving = ref(false);
const reserveAllocation = ref<NonNullable<CaseInvoiceRecord['allocations']>[number]>();
const reserveAmount = ref<number>();
const reserveOccurredAt = ref<string>();
const reserveRemark = ref('');
const reserveFlag = ref(false);
const reserveIdempotencyKey = ref('');
const paymentHistoryOpen = ref(false);
const paymentHistoryAllocation = ref<NonNullable<CaseInvoiceRecord['allocations']>[number]>();
const deletingTransactionId = ref<string>();
const downloadingInvoiceId = ref<string>();
const getDatePopupContainer = (trigger: HTMLElement) => trigger.parentElement ?? trigger;
const loading = ref(false);
const failed = ref(false);
let sequence = 0;

const summary = computed(() => detail.value?.summary);
const canViewFinancialTotals = computed(() => detail.value?.canViewFinancialTotals === true);
const canSubmitAdjustments = computed(() => detail.value?.canSubmitAdjustment ?? detail.value?.canSubmitTransaction ?? false);
const hasIssuedInvoice = computed(() => detail.value?.invoices.some((invoice) => invoice.invoiceStatus === 'issued'));
const pendingTransactions = computed(() => detail.value?.pendingTransactions ?? detail.value?.pendingReceipts ?? []);
const financeRows = computed(() => {
  const rows = [
    ...pendingTransactions.value,
    ...(detail.value?.approvedTransactions ?? []),
    ...(detail.value?.rejectedTransactions ?? []),
    ...(detail.value?.transactions ?? []),
  ];
  return [...new Map(rows.map((row) => [row.id, row])).values()];
});
const receiptRows = computed(() => financeRows.value.filter((row) => row.transactionType === 'receipt'));
const refundRows = computed(() => financeRows.value.filter((row) => row.transactionType === 'refund'));
const voidRows = computed(() => financeRows.value.filter((row) => row.transactionType === 'invoice_void'));
const invoiceRefundRows = computed(() => financeRows.value.filter((row) => row.transactionType === 'invoice_refund'));
const remaining = computed(() => (summary.value?.cumulativeReceivable ?? 0)
  - (summary.value?.cumulativeReceived ?? 0)
  - (pendingTransactions.value.filter((row) => row.transactionType === 'receipt')
    .reduce((total, row) => total + Number(row.amount), 0)));
const currency = new Intl.NumberFormat('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const feeLabels: Record<string, string> = { lawyer_fee: '律师费' };
const invoiceLabels: Record<string, string> = {
  unissued: '未开票', pending: '待审核', approved: '已通过', applied: '已申请', issued: '已开票', rejected: '已退回', canceled: '已取消',
};
const paymentLabels: Record<string, string> = {
  bank_transfer: '银行转账', cash: '现金', wechat: '微信支付', alipay: '支付宝', other: '其他',
};
const settlementLabels: Record<string, string> = { pending: '待处理', completed: '已完成', canceled: '已取消' };
const paymentColumns: TableColumnsType<CaseInvoiceAllocationPayment> = [
  { title: '支付金额', dataIndex: 'amount', align: 'center', width: 140,
    customRender: ({ text }) => currency.format(Number(text)) },
  { title: '是否预留款', dataIndex: 'reserveFlag', align: 'center', width: 120,
    customRender: ({ text }) => text ? '是' : '否' },
  { title: '支付时间', dataIndex: 'occurredAt', align: 'center', width: 180,
    customRender: ({ text }) => String(text ?? '').replace('T', ' ') },
  { title: '登记人', dataIndex: 'operatorName', align: 'center', ellipsis: true, width: 120 },
  { title: '备注', dataIndex: 'remark', align: 'center', ellipsis: true, width: 200 },
];
type InvoiceAllocation = NonNullable<CaseInvoiceRecord['allocations']>[number];
function allocationReturned(invoice: CaseInvoiceRecord) {
  return invoice.invoiceStatus === 'rejected';
}
function allocationUnpaidReserve(allocation: InvoiceAllocation) {
  const unpaid = allocation.remainingReserve
    ?? Number(allocation.reservePayable ?? 0) - Number(allocation.reservePaid ?? 0);
  return Math.max(0, Number(unpaid));
}
function allocationUnpaidTotal(allocation: InvoiceAllocation) {
  const unpaid = allocation.remainingRegular != null && allocation.remainingReserve != null
    ? Number(allocation.remainingRegular) + Number(allocation.remainingReserve)
    : Number(allocation.payableTotal ?? 0) - Number(allocation.paidTotal ?? allocation.reservePaid ?? 0);
  return Math.max(0, unpaid);
}
const paymentOutstanding = computed(() => {
  const allocation = reserveAllocation.value;
  if (!allocation) return 0;
  const reserveUnpaid = Number(allocation.reservePayable ?? 0) - Number(allocation.reservePaid ?? 0);
  const ordinaryUnpaid = Number(allocation.payableTotal ?? 0) - Number(allocation.reservePayable ?? 0)
    - (Number(allocation.paidTotal ?? allocation.reservePaid ?? 0) - Number(allocation.reservePaid ?? 0));
  return Math.max(0, reserveFlag.value
    ? allocation.remainingReserve ?? reserveUnpaid
    : allocation.remainingRegular ?? ordinaryUnpaid);
});
const receiptColumns: TableColumnsType<CaseFinanceTransaction> = [
  { title: '付款方名称', dataIndex: 'counterpartyName', ellipsis: true, width: 160 },
  { title: '费用类型', dataIndex: 'feeType', align: 'center', width: 100 },
  { title: '收款金额', dataIndex: 'amount', align: 'right', width: 130 },
  { title: '到账时间', dataIndex: 'occurredAt', align: 'center', width: 160 },
  { title: '支付方式', dataIndex: 'paymentMethod', align: 'center', width: 110 },
  { title: '开票情况', dataIndex: 'invoiceStatus', align: 'center', width: 100 },
  { title: '关联发票', dataIndex: 'invoiceId', ellipsis: true, width: 220 },
  { title: '备注', dataIndex: 'remark', ellipsis: true, width: 180 },
  { title: '预留提取', dataIndex: 'reserveFlag', align: 'center', width: 100 },
  { title: '操作', key: 'action', fixed: 'right', align: 'center', width: 180 },
];
const refundColumns: TableColumnsType<CaseFinanceTransaction> = [
  { title: '收款方名称', dataIndex: 'counterpartyName', ellipsis: true, width: 160 },
  { title: '收款方银行卡号', dataIndex: 'accountNumberSnapshot', ellipsis: true, width: 180 },
  { title: '收款方开户行', dataIndex: 'bankName', ellipsis: true, width: 150 },
  { title: '退款金额', dataIndex: 'amount', align: 'right', width: 130 },
  { title: '退款时间', dataIndex: 'occurredAt', align: 'center', width: 160 },
  { title: '关联审批单', dataIndex: 'approvalReference', ellipsis: true, width: 140 },
  { title: '填报人', dataIndex: 'applicantName', ellipsis: true, width: 110 },
  { title: '填报时间', dataIndex: 'submittedAt', align: 'center', width: 160 },
  { title: '退款状态', dataIndex: 'settlementStatus', align: 'center', width: 110 },
  { title: '操作', key: 'action', fixed: 'right', align: 'center', width: 180 },
];
const invoiceVoidColumns: TableColumnsType<CaseFinanceTransaction> = [
  { title: '退票金额', dataIndex: 'voidAmount', align: 'right', width: 130 },
  { title: '退票原因', dataIndex: 'refundReason', ellipsis: true, width: 220 },
  { title: '退票时间', dataIndex: 'occurredAt', align: 'center', width: 160 },
  { title: '关联审批单', dataIndex: 'approvalReference', ellipsis: true, width: 140 },
  { title: '填报人', dataIndex: 'applicantName', ellipsis: true, width: 110 },
  { title: '填报时间', dataIndex: 'submittedAt', align: 'center', width: 160 },
  { title: '退票状态', dataIndex: 'settlementStatus', align: 'center', width: 110 },
  { title: '操作', key: 'action', fixed: 'right', align: 'center', width: 180 },
];
const invoiceRefundColumns: TableColumnsType<CaseFinanceTransaction> = [
  { title: '收款方名称', dataIndex: 'counterpartyName', ellipsis: true, width: 160 },
  { title: '收款方银行卡号', dataIndex: 'accountNumberSnapshot', ellipsis: true, width: 180 },
  { title: '收款方开户行', dataIndex: 'bankName', ellipsis: true, width: 150 },
  { title: '退款金额', dataIndex: 'amount', align: 'right', width: 130 },
  { title: '退票金额', dataIndex: 'voidAmount', align: 'right', width: 130 },
  { title: '退款退票时间', dataIndex: 'occurredAt', align: 'center', width: 160 },
  { title: '关联审批单', dataIndex: 'approvalReference', ellipsis: true, width: 140 },
  { title: '填报人', dataIndex: 'applicantName', ellipsis: true, width: 110 },
  { title: '填报时间', dataIndex: 'submittedAt', align: 'center', width: 160 },
  { title: '退款退票状态', dataIndex: 'settlementStatus', align: 'center', width: 120 },
  { title: '操作', key: 'action', fixed: 'right', align: 'center', width: 180 },
];
async function load() {
  const current = ++sequence;
  loading.value = true;
  failed.value = false;
  try {
    const result = await getCaseFinance(props.caseId);
    if (current === sequence) {
      detail.value = result;
      emit('scope', canViewFinancialTotals.value, {
        invoices: result.invoices.length,
        transactions: financeRows.value.length,
        receipts: receiptRows.value.length,
        refunds: refundRows.value.length,
        invoiceVoids: voidRows.value.length,
        invoiceRefunds: invoiceRefundRows.value.length,
      });
    }
  } catch {
    if (current === sequence) failed.value = true;
  } finally {
    if (current === sequence) loading.value = false;
  }
}

function invoiceAllocations(invoice: CaseInvoiceRecord) {
  const allocations = invoice.allocations ?? [];
  if (canViewFinancialTotals.value) return allocations;
  const currentUserId = detail.value?.currentUserId ?? user.userInfo?.userId;
  return currentUserId ? allocations.filter((allocation) => allocation.subjectId === currentUserId) : [];
}

function invoiceReceived(invoice: CaseInvoiceRecord) {
  if (invoice.receivedAmount !== undefined) return Number(invoice.receivedAmount);
  if (!canViewFinancialTotals.value) return undefined;
  return detail.value?.transactions
    .filter((transaction) => transaction.transactionType === 'receipt'
      && transaction.invoiceId === invoice.id
      && (transaction.transactionStatus === 'confirmed'
        || (transaction.approvalStatus === 'approved' && transaction.settlementStatus === 'completed')))
    .reduce((total, transaction) => total + Number(transaction.amount), 0) ?? 0;
}

function invoiceTypeLabel(value?: string) {
  return ({ normal: '普票', special: '专票' } as Record<string, string>)[value ?? ''] ?? '未知';
}

function ticketTypeLabel(value?: string) {
  return ({ personal: '个人', company: '单位', enterprise: '单位', unit: '单位' } as Record<string, string>)[value ?? ''] ?? '未知';
}

function openReservePayment(allocation: NonNullable<CaseInvoiceRecord['allocations']>[number]) {
  if (reserveSaving.value || props.readOnly) return;
  reserveAllocation.value = allocation;
  reserveFlag.value = false;
  reserveAmount.value = undefined;
  reserveOccurredAt.value = undefined;
  reserveRemark.value = '';
  reserveIdempotencyKey.value = createIdempotencyKey();
  reserveDialogOpen.value = true;
}

function createIdempotencyKey() {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? `allocation-payment:${crypto.randomUUID()}`
    : `allocation-payment:${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

function openPaymentHistory(allocation: NonNullable<CaseInvoiceRecord['allocations']>[number]) {
  paymentHistoryAllocation.value = allocation;
  paymentHistoryOpen.value = true;
}

async function saveReservePayment() {
  if (reserveSaving.value || props.readOnly || !detail.value?.canCompleteReservePayment) return;
  const allocation = reserveAllocation.value;
  const finance = detail.value;
  if (!allocation?.id || !finance || !reserveAmount.value || reserveAmount.value <= 0 || !reserveOccurredAt.value) {
    message.warning('请填写有效支付金额和支付时间');
    return;
  }
  if (!Number.isFinite(reserveAmount.value)
    || Math.abs(reserveAmount.value * 100 - Math.round(reserveAmount.value * 100)) > 0.000001) {
    message.warning('支付金额最多两位小数');
    return;
  }
  if (reserveAmount.value - paymentOutstanding.value > 0.000001) {
    message.warning('本次支付金额不能超过所选类型的待付金额');
    return;
  }
  reserveSaving.value = true;
  emit('busy', true);
  try {
    await completeCaseReservePayment({
      caseId: props.caseId,
      revision: finance.revision,
      allocationId: allocation.id,
      amount: reserveAmount.value,
      occurredAt: reserveOccurredAt.value,
      remark: reserveRemark.value.trim() || undefined,
      reserveFlag: reserveFlag.value,
      idempotencyKey: reserveIdempotencyKey.value,
    });
    message.success('支付记录已保存');
    reserveDialogOpen.value = false;
    await handleTransactionSaved();
  } catch {
    message.error('支付登记失败，请刷新后重试');
  } finally {
    reserveSaving.value = false;
    emit('busy', false);
  }
}

function allocationShare(
  allocation: NonNullable<CaseInvoiceRecord['allocations']>[number],
  mode?: CaseInvoiceRecord['allocationMode'],
) {
  const ratio = allocation.allocationRatio == null ? '' : `${Number(allocation.allocationRatio)}%`;
  const amount = allocation.allocationAmount == null ? '' : `¥ ${currency.format(allocation.allocationAmount)}`;
  if (mode === 'amount' && ratio && amount) return `${ratio} / ${amount}`;
  return ratio || amount;
}

async function openReceipt() {
  if (props.readOnly) return;
  const caseId = props.caseId;
  if (loading.value || !detail.value || failed.value) await load();
  if (failed.value || caseId !== props.caseId) return;
  if (!detail.value?.canSubmitReceipt) {
    message.warning('当前无法保存收支明细');
    return;
  }
  if (canViewFinancialTotals.value && remaining.value < 0.005) {
    message.info('当前没有可发起的收款金额');
    return;
  }
  transactionModal.value?.openCreate('receipt');
}

async function openFinanceTransaction(type: CaseFinanceTransactionType) {
  if (props.readOnly || loading.value) return;
  if (!detail.value || failed.value) await load();
  if (failed.value || !detail.value) return;
  const canSubmit = type === 'receipt'
    ? detail.value.canSubmitReceipt
    : (detail.value.canSubmitAdjustment ?? detail.value.canSubmitTransaction);
  if (!canSubmit) {
    message.warning('当前无权保存收支明细');
    return;
  }
  transactionModal.value?.openCreate(type);
}

async function handleTransactionSaved() {
  await load();
  emit('changed');
}

async function deleteTransaction(recordValue: unknown) {
  if (!isFinanceTransaction(recordValue)) return;
  const record = recordValue;
  if (deletingTransactionId.value || props.readOnly || !record.canDelete || !detail.value) return;
  deletingTransactionId.value = record.id;
  emit('busy', true);
  try {
    await deleteCaseFinanceTransaction({
      caseId: props.caseId,
      revision: detail.value.revision,
      transactionId: record.id,
    });
    message.success('收支明细已删除');
    await handleTransactionSaved();
  } catch {
    message.error('删除收支明细失败，请刷新后重试');
  } finally {
    deletingTransactionId.value = undefined;
    emit('busy', false);
  }
}

function formatAmount(value?: number) {
  return value === undefined || value === null ? '' : currency.format(Number(value));
}

function settlementLabel(value?: string) {
  return value ? settlementLabels[value] ?? '未知' : '';
}

function openTransaction(record: CaseFinanceTransaction) {
  transactionModal.value?.openDetail(record);
}

function editTransaction(record: CaseFinanceTransaction) {
  transactionModal.value?.openEdit(record);
}

function editInvoiceIssueInfo(invoice: CaseInvoiceRecord) {
  invoiceIssueDrawer.value?.open(invoice);
}

async function downloadInvoice(invoice: CaseInvoiceRecord) {
  if (!invoice.canDownload || downloadingInvoiceId.value) return;
  downloadingInvoiceId.value = invoice.id;
  try {
    await downloadFileFromBlob({
      source: await downloadCaseInvoice(invoice.id),
      fileName: invoice.invoiceFileName || '案件发票',
    });
  } finally {
    downloadingInvoiceId.value = undefined;
  }
}

function isFinanceTransaction(record: unknown): record is CaseFinanceTransaction {
  return typeof record === 'object' && record !== null && 'id' in record
    && 'transactionType' in record && 'transactionStatus' in record;
}

function openTransactionRecord(record: unknown) {
  if (isFinanceTransaction(record)) openTransaction(record);
}

function editTransactionRecord(record: unknown) {
  if (isFinanceTransaction(record)) editTransaction(record);
}

function transactionDisplayValue(key: string, recordValue: unknown) {
  if (!isFinanceTransaction(recordValue)) return '';
  const record = recordValue;
  const value = record[key as keyof CaseFinanceTransaction];
  if (key === 'feeType') return value ? feeLabels[String(value)] ?? '其他' : '';
  if (key === 'amount' || key === 'voidAmount') return formatAmount(value as number | undefined);
  if (key === 'occurredAt' || key === 'submittedAt' || key === 'createTime') return String(value ?? '').replace('T', ' ');
  if (key === 'paymentMethod') return value ? paymentLabels[String(value)] ?? '其他' : '';
  if (key === 'invoiceStatus') return value ? invoiceLabels[String(value)] ?? '未知' : '';
  if (key === 'invoiceId') {
    if (!value) return '未关联';
    const invoice = detail.value?.invoices.find((item) => item.id === value);
    if (!invoice) return '发票记录不可用';
    return [invoice.invoiceTitle, invoice.invoiceNumber].filter(Boolean).join(' · ');
  }
  if (key === 'settlementStatus') return settlementLabel(value == null ? undefined : String(value));
  if (key === 'reserveFlag') return value === 1 ? '是' : '否';
  return value ?? '';
}

function createTransaction(type: CaseFinanceTransactionType) {
  void openFinanceTransaction(type);
}

function receiptRowClass(record: CaseFinanceTransaction) {
  return record.id === props.receiptId ? 'selected-receipt' : '';
}

watch(() => props.caseId, () => {
  reserveDialogOpen.value = false;
  paymentHistoryOpen.value = false;
  detail.value = undefined;
  void load();
}, { immediate: true });

watch([() => props.receiptId, detail], async ([receiptId, finance], [previousId, previousFinance]) => {
  if (!receiptId || !finance || (receiptId === previousId && previousFinance)) return;
  await nextTick();
  const selected = receiptSection.value?.querySelector('.selected-receipt');
  selected?.scrollIntoView({ block: 'nearest' });
}, { flush: 'post' });

defineExpose({ openReceipt, load });
</script>

<template>
  <div class="finance-panel">
    <Alert v-if="failed" type="error" message="财务信息加载失败" show-icon>
      <template #action><Button size="small" @click="load">重试</Button></template>
    </Alert>

    <Spin :spinning="loading">
      <div v-if="detail" class="finance-sections">
        <CaseDataSection id="finance-detail" title="财务详情"
          :description="detail.canViewFinancialTotals === false ? '可查看本案发票及本人的分配记录。' : ''">
          <div v-if="summary" class="finance-summary-grid">
            <div class="finance-summary-card">
              <span>收费方式</span>
              <strong>{{ summary.feeMethod ? feeMethods[summary.feeMethod] || '其他' : '' }}</strong>
            </div>
            <div class="finance-summary-card"><span>累计应收（元）</span><strong>{{ canViewFinancialTotals ? currency.format(summary.cumulativeReceivable) : '*****' }}</strong></div>
            <div class="finance-summary-card"><span>累计开票（元）</span><strong>{{ canViewFinancialTotals ? currency.format(summary.cumulativeInvoiced) : '*****' }}</strong></div>
            <div class="finance-summary-card"><span>累计已收（元）</span><strong>{{ canViewFinancialTotals ? currency.format(summary.cumulativeReceived) : '*****' }}</strong></div>
            <div class="finance-summary-card"><span>累计已退（元）</span><strong>{{ canViewFinancialTotals ? currency.format(summary.cumulativeRefunded) : '*****' }}</strong></div>
            <div class="finance-summary-card"><span>实际已收（元）</span><strong>{{ canViewFinancialTotals ? currency.format(summary.actualReceived) : '*****' }}</strong></div>
            <div class="finance-summary-card"><span>应付预留款（元）</span><strong>{{ canViewFinancialTotals ? currency.format(summary.payableReserve) : '*****' }}</strong></div>
            <div class="finance-summary-card"><span>已付预留款（元）</span><strong>{{ canViewFinancialTotals ? currency.format(summary.paidReserve) : '*****' }}</strong></div>
          </div>
          <Button v-if="detail.canSubmitReceipt && !readOnly" class="mt-3" type="primary" ghost :disabled="failed || loading || (canViewFinancialTotals && remaining < 0.005)" @click="openReceipt">
            费用收取
          </Button>
        </CaseDataSection>

        <CaseDataSection id="finance-invoices" title="发票">
          <div v-if="detail.invoices.length" class="invoice-list">
            <article v-for="(invoice, index) in detail.invoices" :key="invoice.id" class="invoice-card">
              <header class="invoice-card-header">
                <strong>发票 {{ index + 1 }}</strong>
                <div class="invoice-total">
                  <span>应收：<b>¥ {{ currency.format(Number(invoice.receivableAmount ?? invoice.invoiceAmount)) }}</b></span>
                  <span>已收：<b>{{ invoiceReceived(invoice) === undefined ? '' : `¥ ${currency.format(invoiceReceived(invoice)!)}` }}</b></span>
                </div>
              </header>
              <div class="invoice-basic">
                <div class="invoice-title-info">
                  <span>单位名称/姓名</span><strong>{{ invoice.invoiceTitle || '' }}</strong>
                </div>
                <div class="invoice-title-info">
                  <span>发票号码</span><strong>{{ invoice.invoiceNumber || '' }}</strong>
                </div>
              </div>
              <div class="invoice-meta">
                <div><span>发票类型</span><strong>{{ invoiceTypeLabel(invoice.invoiceType) }}</strong></div>
                <div><span>票据类型</span><strong>{{ ticketTypeLabel(invoice.ticketType) }}</strong></div>
                <div><span>取件方式</span><strong>{{ invoice.collectionMethod === 'courier' ? '快递' : invoice.collectionMethod === 'pickup' ? '自取' : '' }}</strong></div>
                <div><span>服务项目</span><strong>{{ invoice.serviceItem || '' }}</strong></div>
                <div><span>状态</span><strong>{{ invoice.invoiceStatus ? invoiceLabels[invoice.invoiceStatus] ?? '未知' : '' }}</strong></div>
                <div><span>开票时间</span><strong>{{ invoice.issuedAt?.replace('T', ' ') || '' }}</strong></div>
                <div><span>发票金额</span><strong class="invoice-amount">¥ {{ currency.format(Number(invoice.invoiceAmount)) }}</strong></div>
                <div class="invoice-action"><span>操作</span>
                  <div class="invoice-action-links">
                    <Button type="link" :disabled="failed || loading" @click="emit('view', { type: 'invoice', id: invoice.id })">{{ invoice.canResubmitAllocation && !readOnly ? '调整分配' : '查看' }}</Button>
                    <Button v-if="invoice.canDownload" type="link" :loading="downloadingInvoiceId === invoice.id" :disabled="failed || loading || !!downloadingInvoiceId" @click="downloadInvoice(invoice)">下载发票</Button>
                    <Button v-if="invoice.canEditIssueInfo" type="link" :disabled="failed || loading || readOnly" @click="editInvoiceIssueInfo(invoice)">维护开票信息</Button>
                  </div>
                </div>
              </div>
              <div v-if="invoiceAllocations(invoice).length" class="invoice-allocation-wrap">
                <table class="invoice-allocation-table">
                  <thead><tr><th>分配主体</th><th>分配比例/金额</th><th>应付总额</th><th>应付预留款</th><th>已付总额</th><th>已付预留款</th><th>未付总额</th><th>未付预留款</th><th>状态</th><th>支付记录</th><th v-if="detail.canCompleteReservePayment && !readOnly">操作</th></tr></thead>
                  <tbody>
                    <tr v-for="allocation in invoiceAllocations(invoice)" :key="allocation.id || allocation.subjectId">
                      <td><template v-if="allocation.subjectType">{{ invoiceAllocationRoles[allocation.subjectType] ?? '其他' }}：</template>{{ allocation.subjectName }}</td>
                      <td>{{ allocationShare(allocation, invoice.allocationMode) }}</td>
                      <td class="allocation-number">¥ {{ currency.format(Number(allocation.payableTotal ?? 0)) }}</td>
                      <td class="reserve-amount allocation-number">¥ {{ currency.format(Number(allocation.reservePayable ?? 0)) }}</td>
                      <td class="allocation-number">¥ {{ currency.format(Number(allocation.paidTotal ?? allocation.reservePaid ?? 0)) }}</td>
                      <td class="allocation-number">{{ allocation.reservePaid === undefined || allocation.reservePaid === null ? '' : `¥ ${currency.format(Number(allocation.reservePaid))}` }}</td>
                      <td class="allocation-number">¥ {{ currency.format(allocationUnpaidTotal(allocation)) }}</td>
                      <td class="allocation-number">¥ {{ currency.format(allocationUnpaidReserve(allocation)) }}</td>
                      <td class="allocation-state">{{ allocation.consentStatus === 'agreed' ? allocation.subjectType === 'lead_lawyer' ? '已自动同意' : '分配比例已同意' : allocation.consentStatus === 'rejected' ? '分配比例有异议' : allocation.consentStatus === 'pending' ? allocationReturned(invoice) ? '已取消确认' : '待确认分配比例' : '' }}</td>
                      <td class="allocation-state"><Button type="link" :disabled="!allocation.payments?.length || loading || failed" @click="openPaymentHistory(allocation)">查看{{ allocation.payments?.length ? `（${allocation.payments.length}）` : '' }}</Button></td>
                      <td v-if="detail.canCompleteReservePayment && !readOnly" class="allocation-state"><Button type="link" :disabled="failed || loading || reserveSaving || !invoice.canRegisterPayment || Number(allocation.payableTotal ?? 0) <= Number(allocation.paidTotal ?? allocation.reservePaid ?? 0)" @click="openReservePayment(allocation)">登记支付</Button></td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <p class="invoice-tax-note">ⓘ 上述金额为税前金额</p>
            </article>
          </div>
          <div v-else class="finance-empty">暂无发票</div>
        </CaseDataSection>

        <CaseDataSection v-if="canViewFinancialTotals" id="finance-transactions" title="收支明细">
          <div ref="receiptSection" class="finance-sections">
            <section id="finance-receipts" class="transaction-group">
              <div class="transaction-group-heading">
                <h3>收费</h3>
                <Button v-if="detail.canSubmitReceipt" type="primary" ghost :disabled="failed || loading || readOnly" @click="createTransaction('receipt')">新增收费</Button>
              </div>
              <Table :columns="receiptColumns" :data-source="receiptRows" :pagination="false"
                :scroll="{ x: 1520 }" :loading="loading" :row-class-name="receiptRowClass" row-key="id" size="small">
                <template #bodyCell="{ column, record }">
                  <template v-if="column.dataIndex">{{ transactionDisplayValue(String(column.dataIndex), record) }}</template>
                  <div v-else-if="column.key === 'action'" class="transaction-row-actions">
                    <Button v-if="!readOnly && record.canEdit" type="link" size="small" :disabled="failed || loading" @click="editTransactionRecord(record)">编辑</Button>
                    <Button type="link" size="small" :disabled="failed || loading" @click="openTransactionRecord(record)">查看</Button>
                    <Popconfirm v-if="!readOnly && record.canDelete" title="确认删除这条收支明细？" ok-text="删除" cancel-text="取消" :disabled="failed || loading || deletingTransactionId === record.id" @confirm="deleteTransaction(record)">
                      <Button type="link" danger size="small" :loading="deletingTransactionId === record.id" :disabled="failed || loading || !!deletingTransactionId">删除</Button>
                    </Popconfirm>
                  </div>
                </template>
              </Table>
            </section>
            <section id="finance-refunds" class="transaction-group">
              <div class="transaction-group-heading">
                <h3>退费</h3>
                <Button v-if="canSubmitAdjustments" type="primary" ghost :disabled="failed || loading || readOnly" @click="createTransaction('refund')">新增退费</Button>
              </div>
              <Table :columns="refundColumns" :data-source="refundRows" :pagination="false"
                :scroll="{ x: 1500 }" :loading="loading" row-key="id" size="small">
                <template #bodyCell="{ column, record }">
                  <template v-if="column.dataIndex">{{ transactionDisplayValue(String(column.dataIndex), record) }}</template>
                  <div v-else-if="column.key === 'action'" class="transaction-row-actions">
                    <Button v-if="!readOnly && record.canEdit" type="link" size="small" :disabled="failed || loading" @click="editTransactionRecord(record)">编辑</Button>
                    <Button type="link" size="small" :disabled="failed || loading" @click="openTransactionRecord(record)">查看</Button>
                    <Popconfirm v-if="!readOnly && record.canDelete" title="确认删除这条收支明细？" ok-text="删除" cancel-text="取消" :disabled="failed || loading || deletingTransactionId === record.id" @confirm="deleteTransaction(record)">
                      <Button type="link" danger size="small" :loading="deletingTransactionId === record.id" :disabled="failed || loading || !!deletingTransactionId">删除</Button>
                    </Popconfirm>
                  </div>
                </template>
              </Table>
            </section>
            <section id="finance-invoice-voids" class="transaction-group">
              <div class="transaction-group-heading">
                <h3>退票</h3>
                <Button v-if="canSubmitAdjustments" type="primary" ghost :disabled="failed || loading || readOnly || !hasIssuedInvoice"
                  :title="hasIssuedInvoice ? undefined : '本案暂无已开具的发票'" @click="createTransaction('invoice_void')">新增退票</Button>
              </div>
              <Table :columns="invoiceVoidColumns" :data-source="voidRows" :pagination="false"
                :scroll="{ x: 1250 }" :loading="loading" row-key="id" size="small">
                <template #bodyCell="{ column, record }">
                  <template v-if="column.dataIndex">{{ transactionDisplayValue(String(column.dataIndex), record) }}</template>
                  <div v-else-if="column.key === 'action'" class="transaction-row-actions">
                    <Button v-if="!readOnly && record.canEdit" type="link" size="small" :disabled="failed || loading" @click="editTransactionRecord(record)">编辑</Button>
                    <Button type="link" size="small" :disabled="failed || loading" @click="openTransactionRecord(record)">查看</Button>
                    <Popconfirm v-if="!readOnly && record.canDelete" title="确认删除这条收支明细？" ok-text="删除" cancel-text="取消" :disabled="failed || loading || deletingTransactionId === record.id" @confirm="deleteTransaction(record)">
                      <Button type="link" danger size="small" :loading="deletingTransactionId === record.id" :disabled="failed || loading || !!deletingTransactionId">删除</Button>
                    </Popconfirm>
                  </div>
                </template>
              </Table>
            </section>
            <section id="finance-invoice-refunds" class="transaction-group">
              <div class="transaction-group-heading">
                <h3>退票退费</h3>
                <Button v-if="canSubmitAdjustments" type="primary" ghost :disabled="failed || loading || readOnly || !hasIssuedInvoice"
                  :title="hasIssuedInvoice ? undefined : '本案暂无已开具的发票'" @click="createTransaction('invoice_refund')">新增退票退费</Button>
              </div>
              <Table :columns="invoiceRefundColumns" :data-source="invoiceRefundRows" :pagination="false"
                :scroll="{ x: 1650 }" :loading="loading" row-key="id" size="small">
                <template #bodyCell="{ column, record }">
                  <template v-if="column.dataIndex">{{ transactionDisplayValue(String(column.dataIndex), record) }}</template>
                  <div v-else-if="column.key === 'action'" class="transaction-row-actions">
                    <Button v-if="!readOnly && record.canEdit" type="link" size="small" :disabled="failed || loading" @click="editTransactionRecord(record)">编辑</Button>
                    <Button type="link" size="small" :disabled="failed || loading" @click="openTransactionRecord(record)">查看</Button>
                    <Popconfirm v-if="!readOnly && record.canDelete" title="确认删除这条收支明细？" ok-text="删除" cancel-text="取消" :disabled="failed || loading || deletingTransactionId === record.id" @confirm="deleteTransaction(record)">
                      <Button type="link" danger size="small" :loading="deletingTransactionId === record.id" :disabled="failed || loading || !!deletingTransactionId">删除</Button>
                    </Popconfirm>
                  </div>
                </template>
              </Table>
            </section>
          </div>
        </CaseDataSection>
      </div>
    </Spin>
    <CaseFinanceTransactionModal :key="`${caseId}-${readOnly ? 'view' : 'edit'}`" ref="transactionModal" :case-id="caseId" :case-title="caseTitle" :read-only="readOnly"
      :default-payer-name="defaultPayerName" :detail="detail"
      @saved="handleTransactionSaved" @busy="emit('busy', $event)" />
    <CaseInvoiceIssueDrawer v-if="!readOnly" ref="invoiceIssueDrawer" :case-id="caseId"
      @saved="handleTransactionSaved" @busy="emit('busy', $event)" />
    <Modal
      v-if="detail?.canCompleteReservePayment && !readOnly"
      v-model:open="reserveDialogOpen" title="登记支付" :z-index="1100"
      :closable="!reserveSaving" :mask-closable="!reserveSaving" :keyboard="!reserveSaving"
      :confirm-loading="reserveSaving" :cancel-button-props="{ disabled: reserveSaving }" ok-text="保存"
      @ok="saveReservePayment"
    >
      <Form :label-col="{ span: 6 }" :wrapper-col="{ span: 18 }" class="reserve-form">
        <FormItem label="分配人员">{{ reserveAllocation?.subjectName }}</FormItem>
        <FormItem label="本次是否预留款"><Checkbox v-model:checked="reserveFlag" :disabled="reserveSaving">预留款</Checkbox></FormItem>
        <FormItem :label="reserveFlag ? '待付预留款' : '待付普通款'">¥ {{ currency.format(paymentOutstanding) }}</FormItem>
        <FormItem label="本次支付" required><InputNumber v-model:value="reserveAmount" :min="0.01" :max="paymentOutstanding" :precision="2" :controls="false" :disabled="reserveSaving || paymentOutstanding < 0.01" addon-after="元" class="full-width" /></FormItem>
        <FormItem label="支付时间" required><DatePicker v-model:value="reserveOccurredAt" show-time value-format="YYYY-MM-DD HH:mm:ss" format="YYYY-MM-DD HH:mm:ss" :get-popup-container="getDatePopupContainer" :disabled="reserveSaving" class="full-width" /></FormItem>
        <FormItem label="备注"><Input.TextArea v-model:value="reserveRemark" :maxlength="1000" :rows="2" show-count :disabled="reserveSaving" /></FormItem>
      </Form>
    </Modal>
    <Modal v-model:open="paymentHistoryOpen" :title="`${paymentHistoryAllocation?.subjectName ?? ''}支付记录`"
      :footer="null" :width="820" :z-index="1100" wrap-class-name="payment-history-modal">
      <Table :columns="paymentColumns" :data-source="paymentHistoryAllocation?.payments ?? []"
        row-key="id" :pagination="false" :loading="false" :scroll="{ x: 760, y: 400 }" size="small" />
    </Modal>
  </div>
</template>

<style scoped>
.finance-panel, .finance-sections { display: grid; grid-template-columns: minmax(0, 1fr); gap: 16px; min-width: 0; }
.finance-panel :deep(.data-section), .finance-panel :deep(.section-content) { min-width: 0; max-width: 100%; }
.finance-summary-grid { display: grid; grid-template-columns: repeat(8, minmax(0, 1fr)); gap: 14px; }
.finance-summary-card { display: flex; min-height: 108px; flex-direction: column; align-items: center; justify-content: center; gap: 8px; padding: 14px 10px; background: hsl(var(--muted) / 0.36); text-align: center; }
.finance-summary-card span { color: hsl(var(--muted-foreground)); font-size: 13px; }
.finance-summary-card strong { color: hsl(var(--foreground)); font-size: 18px; font-weight: 600; overflow-wrap: anywhere; }
.finance-panel :deep(.ant-table-thead > tr > th) { text-align: center; }
.finance-panel :deep(.ant-table-wrapper) { width: 100%; min-width: 0; max-width: 100%; }
.finance-panel :deep(.ant-table-content) { max-width: 100%; }
.finance-panel :deep(.selected-receipt > td) { background: hsl(var(--primary) / 0.1); }
.finance-sections h4, .transaction-group-heading h3 { margin: 0; color: hsl(var(--primary)); font-size: 14px; font-weight: 600; }
.transaction-group { display: grid; grid-template-columns: minmax(0, 1fr); gap: 10px; min-width: 0; }
.transaction-group-heading { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; }
.transaction-row-actions { display: flex; justify-content: center; gap: 4px; }
.reserve-form { padding-top: 12px; }
.invoice-list { display: grid; gap: 16px; }
.invoice-card { container-type: inline-size; min-width: 0; padding: 16px; border: 1px solid hsl(var(--border)); background: hsl(var(--background)); }
.invoice-card-header { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px 20px; padding-bottom: 12px; border-bottom: 1px solid hsl(var(--border)); }
.invoice-total { display: flex; flex-wrap: wrap; gap: 18px; color: hsl(var(--muted-foreground)); }
.invoice-total b { color: #22c55e; }
.invoice-basic { display: flex; flex-wrap: wrap; gap: 20px 48px; padding: 16px 0; }
.invoice-title-info, .invoice-meta > div { display: grid; min-width: 0; gap: 6px; }
.invoice-title-info span, .invoice-meta span { color: hsl(var(--muted-foreground)); font-size: 12px; }
.invoice-title-info strong, .invoice-meta strong { overflow-wrap: anywhere; font-weight: 500; }
.invoice-meta { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)) minmax(0, 1.9fr) minmax(0, 1.3fr) max-content; gap: 12px; padding-bottom: 16px; }
.invoice-action-links { display: flex; align-items: center; gap: 10px; overflow-x: auto; }
.invoice-action-links .ant-btn { flex: none; padding: 0; white-space: nowrap; }
.invoice-amount, .reserve-amount { color: #ff4d4f; }
.invoice-allocation-wrap { overflow-x: auto; }
.invoice-allocation-table { width: 100%; min-width: 1360px; border-collapse: collapse; }
.invoice-allocation-table th, .invoice-allocation-table td { padding: 10px 8px; border-bottom: 1px solid hsl(var(--border)); text-align: left; }
.invoice-allocation-table th { color: hsl(var(--muted-foreground)); background: hsl(var(--muted) / 0.4); font-weight: 500; text-align: center; }
.invoice-allocation-table .allocation-number { text-align: right; white-space: nowrap; }
.invoice-allocation-table .allocation-state { text-align: center; }
.invoice-tax-note { margin: 14px 0 0; color: #ff7875; font-size: 12px; }
.finance-empty { padding: 32px; color: hsl(var(--muted-foreground)); text-align: center; }
:global(.payment-history-modal .ant-modal-title) { text-align: center; }
:global(.payment-history-modal .ant-table-thead > tr > th),
:global(.payment-history-modal .ant-table-tbody > tr > td) { text-align: center; }
@media (max-width: 1200px) { .finance-summary-grid { grid-template-columns: repeat(4, minmax(0, 1fr)); } }
@container (max-width: 760px) {
  .invoice-meta { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .invoice-action { grid-column: 1 / -1; }
}
@container (max-width: 480px) {
  .invoice-meta { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 600px) {
  .finance-summary-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
  .finance-summary-card { min-height: 88px; padding: 10px 6px; }
  .finance-summary-card strong { font-size: 16px; }
  .invoice-card { padding: 12px; }
}
</style>
