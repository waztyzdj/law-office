<script setup lang="ts">
import type {
  CaseFinanceDetail,
  CaseFinanceTransaction,
  CaseFinanceTransactionType,
  CaseInvoiceRecord,
  SubmitCaseFinanceTransactionRequest,
  UpdateCaseFinanceTransactionRequest,
} from "#/api/case/finance";

import { computed, reactive, ref } from "vue";
import {
  Button,
  DatePicker,
  Descriptions,
  DescriptionsItem,
  Form,
  FormItem,
  Input,
  InputNumber,
  Drawer,
  Radio,
  Select,
  message,
} from "ant-design-vue";

import {
  submitCaseFinanceTransaction,
  updateCaseFinanceTransaction,
} from "#/api/case/finance";

const props = defineProps<{
  caseId: string;
  caseTitle: string;
  defaultPayerName?: string;
  detail?: CaseFinanceDetail;
  readOnly?: boolean;
}>();
const emit = defineEmits<{ saved: []; busy: [value: boolean] }>();

const open = ref(false);
const saving = ref(false);
const viewMode = ref<"create" | "edit" | "detail">("create");
const record = ref<CaseFinanceTransaction>();
const selectedRecord = computed(() => record.value);
const form = reactive({
  transactionType: "receipt" as CaseFinanceTransactionType,
  amount: undefined as number | undefined,
  feeType: "lawyer_fee",
  counterpartyName: "",
  accountNumberSnapshot: "",
  bankName: "",
  occurredAt: undefined as string | undefined,
  paymentMethod: "",
  invoiceStatus: "unissued",
  invoiceId: undefined as string | undefined,
  voidAmount: undefined as number | undefined,
  reserveFlag: false,
  reserveAmount: undefined as number | undefined,
  approvalReference: "",
  refundReason: "",
  remark: "",
});
const feeTypeOptions = computed(() => {
  const options = [{ label: "律师费", value: "lawyer_fee" }];
  if (form.feeType && !options.some((option) => option.value === form.feeType)) {
    options.unshift({ label: "其他", value: form.feeType });
  }
  return options;
});
const paymentMethodOptions = computed(() => {
  const options = [
    { label: "银行转账", value: "bank_transfer" },
    { label: "现金", value: "cash" },
    { label: "微信支付", value: "wechat" },
    { label: "支付宝", value: "alipay" },
    { label: "其他", value: "other" },
  ];
  if (form.paymentMethod && !options.some((option) => option.value === form.paymentMethod)) {
    options.unshift({ label: "其他", value: form.paymentMethod });
  }
  return options;
});
const invoiceStatusOptions = computed(() => {
  const options = [
    { label: "未开票", value: "unissued" },
    { label: "已开票", value: "issued" },
  ];
  if (form.invoiceStatus && !options.some((option) => option.value === form.invoiceStatus)) {
    options.unshift({ label: "未知", value: form.invoiceStatus });
  }
  return options;
});

const editableReceiptCredit = computed(() => {
  const item = record.value;
  if (viewMode.value !== "edit" || item?.transactionType !== "receipt" ||
      item.settlementStatus === "canceled") return 0;
  const occupiesInvoice = item.approvalStatus == null
    ? ["pending", "confirmed"].includes(item.transactionStatus)
    : ["pending", "approved"].includes(item.approvalStatus);
  return occupiesInvoice ? Math.round(Number(item.amount) * 100) : 0;
});
const receiptInvoiceOptions = computed(() =>
  (props.detail?.invoices ?? [])
    .filter((invoice) => ["approved", "issued"].includes(invoice.invoiceStatus))
    .map((invoice) => {
      const credit = invoice.id === record.value?.invoiceId ? editableReceiptCredit.value : 0;
      const remainingCents = invoice.allocatedReceiptAmount == null ? 0 : Math.max(0,
        Math.round(invoice.invoiceAmount * 100) - Math.round(invoice.allocatedReceiptAmount * 100) + credit,
      );
      return {
        label: `${invoiceTitle(invoice)} · 可关联 ¥${(remainingCents / 100).toFixed(2)}`,
        value: invoice.id,
        disabled: remainingCents === 0,
        remainingCents,
      };
    }),
);
const invoiceOptions = computed(() =>
  (props.detail?.invoices ?? [])
    .filter((invoice) =>
      isInvoiceOperation.value
        ? invoice.invoiceStatus === "issued"
        : ["approved", "issued"].includes(invoice.invoiceStatus),
    )
    .map((invoice) => ({
      label: `${invoice.invoiceTitle} · ¥${Number(invoice.invoiceAmount).toFixed(2)}${
        isRefund.value
          ? ` · 可退 ¥${availableInvoiceRefund(invoice).toFixed(2)}`
          : ""
      }`,
      value: invoice.id,
    })),
);
const selectedInvoice = computed(() =>
  props.detail?.invoices.find((invoice) => invoice.id === form.invoiceId),
);
const isRefund = computed(
  () =>
    form.transactionType === "refund" ||
    form.transactionType === "invoice_refund",
);
const isInvoiceOperation = computed(
  () =>
    form.transactionType === "invoice_void" ||
    form.transactionType === "invoice_refund",
);
const selectedInvoiceRefundable = computed(() =>
  selectedInvoice.value ? availableInvoiceRefund(selectedInvoice.value) : 0,
);
const refundAmountHint = computed(() => {
  if (!isRefund.value || !selectedInvoice.value) return undefined;
  return `该发票当前可退金额为 ¥${selectedInvoiceRefundable.value.toFixed(2)}`;
});
const canEditRecord = computed(
  () =>
    !props.readOnly &&
    record.value?.canEdit === true,
);
const invoiceTitle = (invoice?: CaseInvoiceRecord) => {
  if (!invoice) return "发票记录不可用";
  return [invoice.invoiceTitle, invoice.invoiceNumber].filter(Boolean).join(" · ");
};
const formatCurrency = (value?: number | string | null) =>
  value == null ? "" : `¥ ${Number(value).toFixed(2)}`;
const transactionTypeLabels: Record<CaseFinanceTransactionType, string> = {
  receipt: "收费",
  refund: "退费",
  invoice_void: "退票",
  invoice_refund: "退票退费",
};
const transactionTypes: CaseFinanceTransactionType[] = [
  "receipt",
  "refund",
  "invoice_void",
  "invoice_refund",
];

function availableInvoiceRefund(invoice: CaseInvoiceRecord) {
  const reserved = [
    ...(props.detail?.pendingTransactions ?? []),
    ...(props.detail?.approvedTransactions ?? []),
  ]
    .filter((transaction) => transaction.id !== (viewMode.value === "edit" ? record.value?.id : undefined))
    .filter((transaction) => transaction.invoiceId === invoice.id)
    .filter((transaction) => ["refund", "invoice_refund"].includes(transaction.transactionType))
    .reduce((total, transaction) => total + Number(transaction.amount ?? 0), 0);
  return Math.max(Number(invoice.receivedAmount ?? 0) - reserved, 0);
}
const settlementLabels: Record<string, string> = {
  pending: "待处理",
  completed: "已完成",
  canceled: "已取消",
};

function resetForm(type: CaseFinanceTransactionType) {
  Object.assign(form, {
    transactionType: type,
    amount: undefined,
    feeType: "lawyer_fee",
    counterpartyName: "",
    accountNumberSnapshot: "",
    bankName: "",
    occurredAt: undefined,
    paymentMethod: "",
    invoiceStatus: "unissued",
    invoiceId: undefined,
    voidAmount: undefined,
    reserveFlag: false,
    reserveAmount: undefined,
    approvalReference: "",
    refundReason: "",
    remark: "",
  });
}

function handleTransactionTypeChange(value: unknown) {
  if (
    typeof value === "string" &&
    transactionTypes.includes(value as CaseFinanceTransactionType)
  ) {
    resetForm(value as CaseFinanceTransactionType);
  }
}

function handleInvoiceStatusChange(value: unknown) {
  if (value !== "issued") form.invoiceId = undefined;
}

function openCreate(type: CaseFinanceTransactionType) {
  const canSubmit =
    type === "receipt"
      ? props.detail?.canSubmitReceipt
      : (props.detail?.canSubmitAdjustment ??
        props.detail?.canSubmitTransaction);
  if (saving.value || props.readOnly || !canSubmit) return;
  record.value = undefined;
  viewMode.value = "create";
  resetForm(type);
  if (type === "receipt") form.counterpartyName = props.defaultPayerName ?? "";
  open.value = true;
}

function openDetail(item: CaseFinanceTransaction) {
  if (saving.value) return;
  record.value = item;
  form.occurredAt = undefined;
  viewMode.value = "detail";
  open.value = true;
}

function openEdit(item: CaseFinanceTransaction) {
  if (saving.value || props.readOnly || !item.canEdit) return;
  record.value = item;
  viewMode.value = "edit";
  resetForm(item.transactionType as CaseFinanceTransactionType);
  Object.assign(form, {
    amount: item.amount == null ? undefined : Number(item.amount),
    feeType: item.feeType || "lawyer_fee",
    counterpartyName: item.counterpartyName ?? "",
    accountNumberSnapshot: item.accountNumberSnapshot ?? "",
    bankName: item.bankName ?? "",
    occurredAt: item.occurredAt?.replace("T", " "),
    paymentMethod: item.paymentMethod ?? "",
    invoiceStatus: item.invoiceStatus || (item.invoiceId ? "issued" : "unissued"),
    invoiceId: item.transactionType === "receipt" && item.invoiceStatus === "unissued"
      ? undefined
      : item.invoiceId,
    voidAmount: item.voidAmount == null ? undefined : Number(item.voidAmount),
    reserveFlag: item.reserveFlag === 1,
    reserveAmount:
      item.reserveAmount == null ? undefined : Number(item.reserveAmount),
    approvalReference: item.approvalReference ?? "",
    refundReason: item.refundReason ?? "",
    remark: item.remark ?? "",
  });
  open.value = true;
}

function validateForm() {
  if (
    form.transactionType !== "invoice_void" &&
    !form.counterpartyName.trim()
  ) {
    message.warning(isRefund.value ? "请填写收款方名称" : "请填写付款方名称");
    return false;
  }
  if (form.transactionType === "receipt") {
    if (!Number.isFinite(form.amount) || Number(form.amount) <= 0) {
      message.warning("请输入有效收款金额");
      return false;
    }
    if (!form.occurredAt || !form.paymentMethod) {
      message.warning("请填写到账时间和支付方式");
      return false;
    }
    if (form.invoiceStatus === "issued") {
      const invoice = receiptInvoiceOptions.value.find((option) => option.value === form.invoiceId);
      if (!invoice) {
        message.warning("请选择关联发票");
        return false;
      }
      if (Math.round(Number(form.amount) * 100) > invoice.remainingCents) {
        message.warning(`该发票剩余可关联金额为 ¥${(invoice.remainingCents / 100).toFixed(2)}`);
        return false;
      }
    }
    if (
      form.reserveFlag &&
      (!Number.isFinite(form.reserveAmount) || Number(form.reserveAmount) < 0)
    ) {
      message.warning("请输入有效预留提取金额");
      return false;
    }
  }
  if (
    isRefund.value &&
    (!form.accountNumberSnapshot.trim() ||
      !form.bankName.trim() ||
      !Number.isFinite(form.amount) ||
      Number(form.amount) <= 0 ||
      !form.refundReason.trim())
  ) {
    message.warning(
      "请填写收款方银行卡号、开户行、退款金额和退款原因",
    );
    return false;
  }
  if (
    isInvoiceOperation.value &&
    (!form.invoiceId ||
      !Number.isFinite(form.voidAmount) ||
      Number(form.voidAmount) <= 0)
  ) {
    message.warning("请选择关联发票并填写退票金额");
    return false;
  }
  if (
    isRefund.value &&
    form.invoiceId &&
    selectedInvoice.value &&
    Number(form.amount) > selectedInvoiceRefundable.value
  ) {
    message.warning(
      `该发票当前可退金额为 ¥${selectedInvoiceRefundable.value.toFixed(2)}`,
    );
    return false;
  }
  if (
    form.transactionType === "invoice_void" &&
    (!form.occurredAt || !form.refundReason.trim())
  ) {
    message.warning("请填写退票时间和退票原因");
    return false;
  }
  if (
    isInvoiceOperation.value &&
    selectedInvoice.value &&
    Number(form.voidAmount) > Number(selectedInvoice.value.invoiceAmount)
  ) {
    message.warning("退票金额不能大于发票金额");
    return false;
  }
  return true;
}

function createIdempotencyKey() {
  return typeof crypto !== "undefined" && "randomUUID" in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

async function submit() {
  if (saving.value || !validateForm()) return;
  const detail = props.detail;
  if (!detail) return;
  saving.value = true;
  emit("busy", true);
  try {
    const transactionFields = {
      caseId: props.caseId,
      revision: detail.revision,
      amount: form.transactionType === "invoice_void" ? 0 : Number(form.amount),
      feeType: form.transactionType === "receipt" ? form.feeType : undefined,
      counterpartyName:
        form.transactionType === "invoice_void"
          ? undefined
          : form.counterpartyName.trim(),
      accountNumberSnapshot: isRefund.value
        ? form.accountNumberSnapshot.trim()
        : undefined,
      bankName: isRefund.value ? form.bankName.trim() : undefined,
      occurredAt:
        form.transactionType === "receipt" ||
        form.transactionType === "invoice_void"
          ? form.occurredAt
          : undefined,
      paymentMethod:
        form.transactionType === "receipt" ? form.paymentMethod : undefined,
      invoiceStatus:
        form.transactionType === "receipt" ? form.invoiceStatus : undefined,
      invoiceId: form.transactionType === "receipt" && form.invoiceStatus !== "issued"
        ? undefined
        : form.invoiceId,
      voidAmount: isInvoiceOperation.value
        ? Number(form.voidAmount)
        : undefined,
      reserveFlag:
        form.transactionType === "receipt"
          ? form.reserveFlag
            ? (1 as const)
            : (0 as const)
          : undefined,
      reserveAmount:
        form.transactionType === "receipt" && form.reserveFlag
          ? Number(form.reserveAmount)
          : undefined,
      approvalReference: isRefund.value
        ? form.approvalReference.trim() || undefined
        : undefined,
      refundReason:
        isRefund.value || form.transactionType === "invoice_void"
          ? form.refundReason.trim()
          : undefined,
      remark: form.remark.trim() || undefined,
    };
    if (viewMode.value === "edit" && record.value) {
      const request: UpdateCaseFinanceTransactionRequest = {
        ...transactionFields,
        transactionId: record.value.id,
      };
      await updateCaseFinanceTransaction(request);
      message.success("收支明细已保存");
    } else {
      const request: SubmitCaseFinanceTransactionRequest = {
        ...transactionFields,
        transactionType: form.transactionType,
        counterpartyName:
          form.transactionType === "invoice_void"
            ? ""
            : form.counterpartyName.trim(),
        idempotencyKey: createIdempotencyKey(),
      };
      await submitCaseFinanceTransaction(request);
      message.success("收支明细已保存");
    }
    open.value = false;
    emit("saved");
  } catch {
    message.error(
      viewMode.value === "edit"
        ? "收支明细保存失败，请刷新后重试"
        : "收支明细保存失败，请刷新后重试",
    );
  } finally {
    saving.value = false;
    emit("busy", false);
  }
}

defineExpose({ openCreate, openDetail, openEdit });
</script>

<template>
  <Drawer
    v-model:open="open"
    placement="right"
    :title="
      viewMode === 'detail'
        ? '收支明细详情'
        : viewMode === 'edit'
          ? '编辑收支明细'
          : '收支明细'
    "
    :footer="null"
    :mask="true"
    :mask-style="{ zIndex: 1100 }"
    :mask-closable="!saving"
    :keyboard="!saving"
    :closable="!saving"
    width="min(720px, 100vw)"
    :z-index="1200"
    :root-style="{ zIndex: 1200 }"
  >
    <h3 class="case-title">{{ caseTitle }}</h3>
    <Form
      v-if="viewMode !== 'detail'"
      :label-col="{ span: 6 }"
      :wrapper-col="{ span: 18 }"
      class="finance-transaction-form"
    >
      <FormItem v-if="viewMode === 'create'" label="费用类型" required>
        <Select
          v-model:value="form.transactionType"
          :disabled="saving"
          :options="[
            { label: '收费', value: 'receipt' },
            { label: '退费', value: 'refund' },
            { label: '退票', value: 'invoice_void' },
            { label: '退票退费', value: 'invoice_refund' },
          ]"
          @change="handleTransactionTypeChange"
        />
      </FormItem>
      <template v-if="form.transactionType === 'receipt'">
        <FormItem label="付款方名称" required
          ><Input v-model:value="form.counterpartyName" :disabled="saving"
        /></FormItem>
        <FormItem label="费用类型" required
          ><Select
            v-model:value="form.feeType"
            :disabled="saving"
            :options="feeTypeOptions"
        /></FormItem>
        <FormItem label="收款金额" required
          ><InputNumber
            v-model:value="form.amount"
            :min="0.01"
            :precision="2"
            :controls="false"
            :disabled="saving"
            addon-after="元"
            class="full-width"
        /></FormItem>
        <FormItem label="到账时间" required
          ><DatePicker
            v-model:value="form.occurredAt"
            show-time
            value-format="YYYY-MM-DD HH:mm:ss"
            format="YYYY-MM-DD HH:mm:ss"
            :disabled="saving"
            class="full-width"
        /></FormItem>
        <FormItem label="支付方式" required
          ><Select
            v-model:value="form.paymentMethod"
            :disabled="saving"
            :options="paymentMethodOptions"
        /></FormItem>
        <FormItem label="开票情况"
          ><Select
            v-model:value="form.invoiceStatus"
            :disabled="saving"
            :options="invoiceStatusOptions"
            @change="handleInvoiceStatusChange"
        /></FormItem>
        <FormItem v-if="form.invoiceStatus === 'issued'" label="关联发票" required
          ><Select
            v-model:value="form.invoiceId"
            :options="receiptInvoiceOptions"
            :disabled="saving"
            placeholder="请选择关联发票"
            not-found-content="暂无可关联发票"
        /></FormItem>
        <FormItem label="预留提取"
          ><Radio.Group v-model:value="form.reserveFlag" :disabled="saving"
            ><Radio :value="false">否</Radio
            ><Radio :value="true">是</Radio></Radio.Group
          ></FormItem
        >
        <FormItem v-if="form.reserveFlag" label="预留提取金额" required
          ><InputNumber
            v-model:value="form.reserveAmount"
            :min="0"
            :precision="2"
            :controls="false"
            :disabled="saving"
            addon-after="元"
            class="full-width"
        /></FormItem>
      </template>
      <template v-else-if="isRefund">
        <FormItem label="收款方名称" required
          ><Input v-model:value="form.counterpartyName" :disabled="saving"
        /></FormItem>
        <FormItem label="收款方银行卡号" required
          ><Input v-model:value="form.accountNumberSnapshot" :disabled="saving"
        /></FormItem>
        <FormItem label="收款方开户行" required
          ><Input v-model:value="form.bankName" :disabled="saving"
        /></FormItem>
        <FormItem label="退款金额" required :extra="refundAmountHint"
          ><InputNumber
            v-model:value="form.amount"
            :min="0.01"
            :max="form.invoiceId && isRefund ? selectedInvoiceRefundable : undefined"
            :precision="2"
            :controls="false"
            :disabled="saving || (Boolean(form.invoiceId) && isRefund && selectedInvoiceRefundable <= 0)"
            addon-after="元"
            class="full-width"
        /></FormItem>
        <FormItem v-if="form.transactionType === 'refund'" label="关联发票"
          ><Select
            v-model:value="form.invoiceId"
            allow-clear
            :options="invoiceOptions"
            :disabled="saving"
            placeholder="可选，选择后扣减该发票已收金额"
        /></FormItem>
        <FormItem
          v-if="form.transactionType === 'invoice_refund'"
          label="关联发票"
          required
          ><Select
            v-model:value="form.invoiceId"
            :options="invoiceOptions"
            :disabled="saving"
            placeholder="请选择本案发票"
        /></FormItem>
        <FormItem
          v-if="form.transactionType === 'invoice_refund'"
          label="退票金额"
          required
          ><InputNumber
            v-model:value="form.voidAmount"
            :min="0.01"
            :precision="2"
            :controls="false"
            :disabled="saving"
            addon-after="元"
            class="full-width"
        /></FormItem>
        <FormItem label="关联审批单"
          ><Input v-model:value="form.approvalReference" :disabled="saving"
        /></FormItem>
        <FormItem label="退款原因" required
          ><Input.TextArea
            v-model:value="form.refundReason"
            :maxlength="1000"
            :rows="3"
            show-count
            :disabled="saving"
        /></FormItem>
      </template>
      <template v-else>
        <FormItem label="关联发票" required
          ><Select
            v-model:value="form.invoiceId"
            :options="invoiceOptions"
            :disabled="saving"
            placeholder="请选择本案发票"
        /></FormItem>
        <FormItem label="退票金额" required
          ><InputNumber
            v-model:value="form.voidAmount"
            :min="0.01"
            :precision="2"
            :controls="false"
            :disabled="saving"
            addon-after="元"
            class="full-width"
        /></FormItem>
        <FormItem label="退票原因" required
          ><Input.TextArea
            v-model:value="form.refundReason"
            :maxlength="1000"
            :rows="3"
            show-count
            :disabled="saving"
        /></FormItem>
        <FormItem label="退票时间" required
          ><DatePicker
            v-model:value="form.occurredAt"
            show-time
            value-format="YYYY-MM-DD HH:mm:ss"
            format="YYYY-MM-DD HH:mm:ss"
            :disabled="saving"
            class="full-width"
        /></FormItem>
        <FormItem label="关联审批单"
          ><Input v-model:value="form.approvalReference" :disabled="saving"
        /></FormItem>
      </template>
      <FormItem label="备注"
        ><Input.TextArea
          v-model:value="form.remark"
          :maxlength="1000"
          :rows="2"
          show-count
          :disabled="saving"
      /></FormItem>
    </Form>
    <div v-else-if="selectedRecord" class="finance-transaction-detail">
      <Descriptions
        bordered
        :column="1"
        size="small"
        class="finance-detail-descriptions"
      >
        <DescriptionsItem label="收支类型">{{
          transactionTypeLabels[
            selectedRecord.transactionType as CaseFinanceTransactionType
          ] || "其他收支"
        }}</DescriptionsItem>
        <DescriptionsItem
          :label="
            selectedRecord.transactionType === 'receipt'
              ? '付款方名称'
              : '收款方名称'
          "
          >{{ selectedRecord.counterpartyName || "" }}</DescriptionsItem
        >
        <template v-if="selectedRecord.transactionType !== 'invoice_void'">
          <DescriptionsItem
            :label="
              selectedRecord.transactionType === 'receipt'
                ? '收款金额'
                : '退款金额'
            "
            >{{ formatCurrency(selectedRecord.amount) }}</DescriptionsItem
          >
        </template>
        <template
          v-if="
            selectedRecord.transactionType === 'refund' ||
            selectedRecord.transactionType === 'invoice_refund'
          "
        >
          <DescriptionsItem label="收款方银行卡号">{{
            selectedRecord.accountNumberSnapshot || ""
          }}</DescriptionsItem>
          <DescriptionsItem label="收款方开户行">{{
            selectedRecord.bankName || ""
          }}</DescriptionsItem>
        </template>
        <DescriptionsItem v-if="selectedRecord.invoiceId" label="关联发票">{{
          invoiceTitle(
            detail?.invoices.find(
              (invoice) => invoice.id === selectedRecord?.invoiceId,
            ),
          )
        }}</DescriptionsItem>
        <template
          v-if="
            selectedRecord.transactionType === 'invoice_void' ||
            selectedRecord.transactionType === 'invoice_refund'
          "
        >
          <DescriptionsItem label="退票金额">{{
            formatCurrency(selectedRecord.voidAmount ?? selectedRecord.amount)
          }}</DescriptionsItem>
        </template>
        <DescriptionsItem label="业务时间">{{
          selectedRecord.occurredAt?.replace("T", " ") || ""
        }}</DescriptionsItem>
        <DescriptionsItem label="关联审批单">{{
          selectedRecord.approvalReference || ""
        }}</DescriptionsItem>
        <DescriptionsItem label="填报人">{{
          selectedRecord.applicantName || ""
        }}</DescriptionsItem>
        <DescriptionsItem label="填报时间">{{
          selectedRecord.submittedAt?.replace("T", " ") ||
          selectedRecord.createTime?.replace("T", " ") ||
          ""
        }}</DescriptionsItem>
        <DescriptionsItem label="结算状态">{{
          selectedRecord.settlementStatus
            ? settlementLabels[selectedRecord.settlementStatus] || "未知"
            : ""
        }}</DescriptionsItem>
        <DescriptionsItem label="申请原因">{{
          selectedRecord.refundReason || ""
        }}</DescriptionsItem>
        <DescriptionsItem label="备注">{{
          selectedRecord.remark || ""
        }}</DescriptionsItem>
      </Descriptions>
    </div>
    <template #footer>
      <div class="modal-footer">
        <Button :disabled="saving" @click="open = false">{{
          viewMode === "detail" ? "关闭" : "取消"
        }}</Button>
        <Button
          v-if="viewMode === 'create'"
          type="primary"
          :loading="saving"
          @click="submit"
          >保存</Button
        >
        <Button
          v-else-if="viewMode === 'edit'"
          type="primary"
          :loading="saving"
          @click="submit"
          >保存</Button
        >
        <Button
          v-if="viewMode === 'detail' && canEditRecord"
          type="primary"
          ghost
          :disabled="saving"
          @click="record && openEdit(record)"
          >编辑</Button
        >
      </div>
    </template>
  </Drawer>
</template>

<style scoped>
.case-title {
  margin: 0 0 20px;
  font-size: 16px;
  font-weight: 600;
  overflow-wrap: anywhere;
}
.finance-transaction-form {
  padding-right: 8px;
}
.finance-transaction-detail {
  display: grid;
  gap: 16px;
}
.finance-detail-descriptions {
  min-width: 0;
}
.finance-detail-descriptions :deep(.ant-descriptions-item-content) {
  overflow-wrap: anywhere;
}
.full-width {
  width: 100%;
}
.modal-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 16px;
  border-top: 1px solid hsl(var(--border));
}
</style>
