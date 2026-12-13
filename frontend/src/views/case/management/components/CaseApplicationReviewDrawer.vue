<script setup lang="ts">
import type {
  CaseApplicationType,
  CaseContractApplicationDetail,
  CaseInvoiceApplicationDetail,
  CaseLetter,
  ReviewCaseInvoiceApplicationRequest,
} from "#/api/case/application";
import type {
  CaseFinanceTransaction,
  CaseFinanceTransactionType,
  CaseInvoiceAllocation,
  CaseInvoiceAddress,
  CaseInvoiceReviewOptions,
  CaseInvoiceSupplement,
} from "#/api/case/finance";

import { computed, reactive, ref } from "vue";
import { PlusOutlined, UploadOutlined } from "@ant-design/icons-vue";
import { useVbenDrawer } from "@vben/common-ui";
import { downloadFileFromBlob } from "@vben/utils";
import {
  Alert,
  Button,
  DatePicker,
  Descriptions,
  DescriptionsItem,
  Form,
  FormItem,
  Input,
  Radio,
  Select,
  Spin,
  Tag,
  Upload,
  message,
} from "ant-design-vue";

import {
  applicationStatusLabels,
  getCaseContractApplication,
  getCaseInvoiceApplication,
  getCaseLetter,
  reviewCaseApplication,
  reviewCaseInvoiceApplication,
} from "#/api/case/application";
import { downloadCaseContractApplication } from "#/api/case/contract";
import {
  confirmCaseInvoiceAllocation,
  downloadCaseInvoice,
  getCaseFinance,
  getCaseInvoiceReviewOptions,
  resubmitCaseInvoiceAllocation,
  reviewCaseFinanceTransaction,
  saveCaseInvoiceAddress,
} from "#/api/case/finance";
import { invoiceAllocationRoles } from "../constants";
import { formatLetterContent } from "../letter";
import CaseInvoiceAllocationAdjustmentForm from "./CaseInvoiceAllocationAdjustmentForm.vue";
import CaseInvoiceSupplementForm from "./CaseInvoiceSupplementForm.vue";

type ReviewType = CaseApplicationType | CaseFinanceTransactionType;
interface ReviewItem {
  label: string;
  value?: string | number | boolean | null;
}
const props = withDefaults(defineProps<{ zIndex?: number }>(), {
  zIndex: 1200,
});
const emit = defineEmits<{ saved: []; busy: [value: boolean] }>();
const titles: Record<ReviewType, string> = {
  contract: "合同申请",
  letter: "函件申请",
  invoice: "发票申请",
  receipt: "收费",
  refund: "退费",
  invoice_void: "退票",
  invoice_refund: "退票退费",
};
const financeTransactionLabels: Record<CaseFinanceTransactionType, string> = {
  receipt: "费用收取",
  refund: "退费",
  invoice_void: "退票",
  invoice_refund: "退票退费",
};
function isFinanceReviewType(value: ReviewType): value is CaseFinanceTransactionType {
  return value === "receipt" || value === "refund" || value === "invoice_void" || value === "invoice_refund";
}
const type = ref<ReviewType>("contract");
const financeTransaction = ref<CaseFinanceTransaction>();
const recordId = ref("");
const caseId = ref("");
const caseTitle = ref("");
const revision = ref(0);
const status = ref("");
const canReview = ref(false);
const readOnly = ref(false);
const legacyFinance = ref(false);
const canDownload = ref(false);
const fileName = ref("");
const items = ref<ReviewItem[]>([]);
const reviewItems = ref<ReviewItem[]>([]);
const allocationRows = ref<CaseInvoiceAllocation[]>([]);
const allocationReturned = computed(() => status.value === "rejected");
const canConfirmAllocation = ref(false);
const canResubmitAllocation = ref(false);
const allocationMode = ref<"ratio" | "amount">("ratio");
const invoiceAmount = ref(0);
const allocationAdjustmentForm = ref<InstanceType<typeof CaseInvoiceAllocationAdjustmentForm>>();
const comment = ref("");
const invoiceIssue = reactive<{
  invoiceNumber: string;
  ticketType: "personal" | "company" | undefined;
  issuedAt: string | undefined;
}>({ invoiceNumber: "", ticketType: undefined, issuedAt: undefined });
const invoiceFile = ref<File>();
const invoiceSupplement = ref<CaseInvoiceSupplement>({});
const invoiceOptions = ref<CaseInvoiceReviewOptions>();
const reviewAddressOpened = ref(false);
const savingReviewAddress = ref(false);
const selectedReviewAddressId = ref<string>();
const invoiceAddressSnapshot = ref<CaseInvoiceAddress>();
const showInvoiceAddressSnapshot = ref(false);
const reviewAddressDraft = reactive<CaseInvoiceAddress>(emptyReviewAddress());
const supplementForm = ref<InstanceType<typeof CaseInvoiceSupplementForm>>();
const loading = ref(false);
const failed = ref(false);
const submitting = ref(false);
const downloading = ref(false);
const reviewAddresses = computed(() => {
  const addresses = invoiceOptions.value?.addresses ?? [];
  return showInvoiceAddressSnapshot.value && invoiceAddressSnapshot.value
    ? [{ ...invoiceAddressSnapshot.value, id: "__invoice_snapshot__", defaultFlag: false }, ...addresses]
    : addresses;
});
let invocation = 0;
const financeStatus = computed(() => {
  const transaction = financeTransaction.value;
  if (!transaction) return status.value;
  if (
    transaction.approvalStatus === "rejected" ||
    transaction.transactionStatus === "rejected"
  ) {
    return "rejected";
  }
  if (
    transaction.approvalStatus === "pending" ||
    transaction.transactionStatus === "pending"
  ) {
    return "pending";
  }
  if (transaction.transactionType === "receipt") return "confirmed";
  if (transaction.settlementStatus === "completed") {
    return "completed";
  }
  if (
    transaction.approvalStatus === "approved" ||
    transaction.transactionStatus === "confirmed"
  ) {
    return "approved";
  }
  return transaction.approvalStatus ?? status.value;
});
const statusColor = computed(() =>
  financeStatus.value === "rejected"
    ? "error"
    : financeStatus.value === "pending" ||
        (financeStatus.value === "approved" &&
          (financeTransaction.value?.transactionType === "refund" ||
            financeTransaction.value?.transactionType === "invoice_refund") &&
          financeTransaction.value?.settlementStatus === "pending")
      ? "processing"
      : "success",
);
const statusLabel = computed(() => {
  const transaction = financeTransaction.value;
  if (transaction && isFinanceReviewType(type.value)) {
    if (financeStatus.value === "pending") {
      return transaction.transactionType === "receipt" ? "待确认" : "待审核";
    }
    if (financeStatus.value === "rejected") return "已退回";
    if (transaction.transactionType === "receipt") return "已确认";
    if (financeStatus.value === "completed") return "已完成";
    if (
      (transaction.transactionType === "refund" ||
        transaction.transactionType === "invoice_refund") &&
      financeStatus.value === "approved"
    ) return "待退款";
    return "待处理";
  }
  if (type.value === "invoice") {
    if (status.value === "issued") return "已开票";
    if (status.value === "rejected") return "已退回";
  }
  return status.value
    ? applicationStatusLabels[status.value] || "未知"
    : "";
});
const canReviewInvoice = computed(
  () => type.value === "invoice" && canReview.value,
);
const [Drawer, drawer] = useVbenDrawer({
  zIndex: props.zIndex,
  class: "w-full md:w-[50vw]! md:max-w-none!",
  closeOnClickModal: true,
  showConfirmButton: false,
  onBeforeClose: () => !reviewAddressOpened.value && !savingReviewAddress.value,
  onOpenChange: (open) => {
    if (!open) invocation++;
  },
});
const [AddressDrawer, addressDrawer] = useVbenDrawer({
  zIndex: props.zIndex + 100,
  class: "w-full md:w-[50vw]! md:max-w-none!",
  confirmText: "保存",
  closeOnClickModal: true,
  onConfirm: handleReviewAddressSave,
  onOpenChange: (open) => {
    reviewAddressOpened.value = open;
  },
});
const dateTime = (value?: string) => value?.replace("T", " ");
const invoiceAddressSnapshotId = "__invoice_snapshot__";
function emptyReviewAddress(): CaseInvoiceAddress {
  return {
    id: undefined,
    recipientName: "",
    recipientPhone: "",
    province: "",
    city: "",
    district: "",
    detailAddress: "",
    postalCode: "",
    defaultFlag: false,
  };
}
function reviewAddressSummary(address: CaseInvoiceAddress) {
  return [address.province, address.city, address.district, address.detailAddress]
    .filter(Boolean)
    .join(" ");
}
function copyReviewAddressToSupplement(address: CaseInvoiceAddress) {
  invoiceSupplement.value = {
    ...invoiceSupplement.value,
    recipientName: address.recipientName,
    recipientPhone: address.recipientPhone,
    province: address.province,
    city: address.city,
    district: address.district,
    detailAddress: address.detailAddress,
    postalCode: address.postalCode,
  };
}
function initializeReviewAddress(row: CaseInvoiceApplicationDetail) {
  const snapshot = {
    ...emptyReviewAddress(),
    recipientName: row.recipientName ?? "",
    recipientPhone: row.recipientPhone ?? "",
    province: row.province ?? "",
    city: row.city ?? "",
    district: row.district ?? "",
    detailAddress: row.detailAddress ?? "",
    postalCode: row.postalCode ?? "",
  };
  const hasSnapshot = [
    snapshot.recipientName,
    snapshot.recipientPhone,
    snapshot.province,
    snapshot.city,
    snapshot.district,
    snapshot.detailAddress,
    snapshot.postalCode,
  ].some((value) => value.trim());
  invoiceAddressSnapshot.value = hasSnapshot ? snapshot : undefined;
  const matchingAddress = hasSnapshot
    ? invoiceOptions.value?.addresses.find((address) =>
        address.recipientName === snapshot.recipientName
        && address.recipientPhone === snapshot.recipientPhone
        && address.province === snapshot.province
        && address.city === snapshot.city
        && address.district === snapshot.district
        && address.detailAddress === snapshot.detailAddress
        && (address.postalCode ?? "") === snapshot.postalCode)
    : undefined;
  showInvoiceAddressSnapshot.value = hasSnapshot && !matchingAddress;
  selectedReviewAddressId.value = matchingAddress?.id
    ?? (hasSnapshot ? invoiceAddressSnapshotId : undefined);
  if (matchingAddress) copyReviewAddressToSupplement(matchingAddress);
}
function handleReviewAddressSelect(value: unknown) {
  const id = typeof value === "string" || typeof value === "number" ? String(value) : undefined;
  selectedReviewAddressId.value = id;
  const selected = reviewAddresses.value.find((address) => address.id === id);
  if (selected) copyReviewAddressToSupplement(selected);
}
function handleReviewAddressOpen(createNew = false) {
  const selected = reviewAddresses.value.find((address) => address.id === selectedReviewAddressId.value);
  const editingSavedAddress = !createNew && Boolean(selected?.id && selected.id !== invoiceAddressSnapshotId);
  const draft = createNew ? emptyReviewAddress() : selected ? { ...selected } : emptyReviewAddress();
  if (!editingSavedAddress) draft.id = undefined;
  Object.assign(reviewAddressDraft, draft);
  addressDrawer.setState({ title: createNew ? "新增地址" : "修改地址" }).open();
}
async function handleReviewAddressSave() {
  if (savingReviewAddress.value) return;
  const phone = reviewAddressDraft.recipientPhone.trim();
  if (!reviewAddressDraft.recipientName.trim() || !/^1\d{10}$/.test(phone)
    || !reviewAddressDraft.province.trim() || !reviewAddressDraft.city.trim()
    || !reviewAddressDraft.district.trim() || !reviewAddressDraft.detailAddress.trim()) {
    message.warning("请完整填写收件人、手机号、省市区和详细地址");
    return;
  }
  savingReviewAddress.value = true;
  drawer.lock();
  addressDrawer.lock();
  emit("busy", true);
  try {
    const saved = await saveCaseInvoiceAddress({
      ...reviewAddressDraft,
      caseId: caseId.value,
      recipientName: reviewAddressDraft.recipientName.trim(),
      recipientPhone: phone,
      province: reviewAddressDraft.province.trim(),
      city: reviewAddressDraft.city.trim(),
      district: reviewAddressDraft.district.trim(),
      detailAddress: reviewAddressDraft.detailAddress.trim(),
      postalCode: reviewAddressDraft.postalCode?.trim(),
    });
    if (invoiceOptions.value) {
      const addresses = invoiceOptions.value.addresses
        .filter((address) => address.id !== saved.id)
        .map((address) => saved.defaultFlag ? { ...address, defaultFlag: false } : address);
      invoiceOptions.value = { ...invoiceOptions.value, addresses: [saved, ...addresses] };
    }
    invoiceAddressSnapshot.value = undefined;
    showInvoiceAddressSnapshot.value = false;
    selectedReviewAddressId.value = saved.id;
    copyReviewAddressToSupplement(saved);
    await addressDrawer.close();
  } catch {
    message.error("快递地址保存失败，请重试");
  } finally {
    addressDrawer.unlock();
    drawer.unlock();
    savingReviewAddress.value = false;
    emit("busy", false);
  }
}
function formatAmount(value?: number | string | null) {
  if (value == null || (typeof value === "string" && !value.trim())) return "";
  const amount = Number(value);
  return Number.isFinite(amount) ? amount.toFixed(2) : "";
}
function ticketTypeLabel(value?: string) {
  if (value === "personal") return "个人";
  if (["company", "enterprise", "unit"].includes(value ?? "")) return "单位";
  return "未知";
}
function invoiceIssueFields():
  | Required<
      Pick<
        ReviewCaseInvoiceApplicationRequest,
        "invoiceNumber" | "ticketType" | "issuedAt"
      >
    >
  | undefined {
  const invoiceNumber = invoiceIssue.invoiceNumber.trim();
  if (!invoiceNumber || !invoiceIssue.ticketType || !invoiceIssue.issuedAt) {
    message.warning("审核通过发票申请前，请填写发票号码、票据类型和开票时间");
    return undefined;
  }
  return {
    invoiceNumber,
    ticketType: invoiceIssue.ticketType,
    issuedAt: invoiceIssue.issuedAt,
  };
}
function selectInvoiceFile(file: File) {
  invoiceFile.value = file;
  return false;
}
function applyCommon(
  row:
    | CaseContractApplicationDetail
    | CaseInvoiceApplicationDetail
    | CaseLetter,
) {
  caseTitle.value = row.caseTitle;
  revision.value = row.revision;
  canReview.value = row.canReview && !readOnly.value;
  reviewItems.value = [
    { label: "审核人", value: row.reviewerName },
    { label: "审核时间", value: dateTime(row.reviewedAt) },
    { label: "审核意见", value: row.reviewComment },
  ];
}
async function load() {
  const current = ++invocation;
  loading.value = true;
  failed.value = false;
  canReview.value = false;
  canDownload.value = false;
  canConfirmAllocation.value = false;
  canResubmitAllocation.value = false;
  allocationRows.value = [];
  invoiceOptions.value = undefined;
  selectedReviewAddressId.value = undefined;
  invoiceAddressSnapshot.value = undefined;
  showInvoiceAddressSnapshot.value = false;
  try {
    if (isFinanceReviewType(type.value)) {
      const finance = await getCaseFinance(caseId.value);
      if (current !== invocation) return;
      const row: CaseFinanceTransaction | undefined = [
        ...(finance.pendingReceipts ?? []),
        ...(finance.pendingTransactions ?? []),
        ...(finance.approvedTransactions ?? []),
        ...(finance.rejectedTransactions ?? []),
        ...(finance.transactions ?? []),
      ].find((item) => item.id === recordId.value);
      if (!row) throw new Error("receipt-not-found");
      if (!legacyFinance.value && row.transactionType !== type.value) {
        throw new Error("finance-transaction-type-mismatch");
      }
      financeTransaction.value = row;
      const transactionType = row.transactionType as CaseFinanceTransactionType;
      const transactionLabel =
        financeTransactionLabels[transactionType] || "财务申请";
      drawer.setState({ title: `${transactionLabel}记录` });
      revision.value = finance.revision;
      status.value = row.transactionStatus;
      canReview.value = !readOnly.value && !!row.canReview;
      const amountLabel =
        transactionType === "receipt"
          ? "收款金额（元）"
          : transactionType === "invoice_void"
            ? "退票金额（元）"
            : "退款金额（元）";
      const invoice = row.invoiceId
        ? finance.invoices.find((item) => item.id === row.invoiceId)
        : undefined;
      items.value = [
        ...(transactionType === "receipt"
          ? [
              {
                label: "费用类型",
                value:
                  row.feeType === "lawyer_fee"
                    ? "律师费"
                    : row.feeType
                      ? "其他"
                      : "",
              },
            ]
          : []),
        {
          label: amountLabel,
          value: formatAmount(
            transactionType === "invoice_void" ? row.voidAmount ?? row.amount : row.amount,
          ),
        },
        ...(row.counterpartyName
          ? [{ label: "往来方", value: row.counterpartyName }]
          : []),
        ...(row.accountNumberSnapshot
          ? [{ label: "银行账号", value: row.accountNumberSnapshot }]
          : []),
        ...(row.bankName ? [{ label: "开户行", value: row.bankName }] : []),
        ...(invoice
          ? [
              {
                label: "关联发票",
                value: [invoice.invoiceTitle, invoice.invoiceNumber]
                  .filter(Boolean)
                  .join(" · "),
              },
            ]
          : row.invoiceId
            ? [{ label: "关联发票", value: row.invoiceId }]
            : []),
        ...(transactionType !== "invoice_void" && row.voidAmount != null
          ? [{ label: "退票金额（元）", value: formatAmount(row.voidAmount) }]
          : []),
        ...(row.refundReason
          ? [{ label: "申请原因", value: row.refundReason }]
          : []),
        ...(row.occurredAt
          ? [{ label: "发生时间", value: dateTime(row.occurredAt) }]
          : []),
        { label: "申请人", value: row.applicantName },
        { label: "申请时间", value: dateTime(row.submittedAt ?? row.createTime) },
        { label: "备注", value: row.remark },
      ];
      reviewItems.value =
        transactionType === "receipt" && financeStatus.value === "confirmed"
          ? [
              { label: "确认人", value: row.confirmedName },
              { label: "确认时间", value: dateTime(row.confirmedAt) },
            ]
          : financeStatus.value === "pending"
            ? []
            : [
                { label: "审核人", value: row.reviewerName },
                { label: "审核时间", value: dateTime(row.reviewedAt) },
                { label: "审核意见", value: row.reviewComment },
              ];
    } else if (type.value === "contract") {
      const row = await getCaseContractApplication(recordId.value);
      if (current !== invocation) return;
      if (row.caseId !== caseId.value)
        throw new Error("application-case-mismatch");
      applyCommon(row);
      status.value = row.applicationStatus;
      canDownload.value = row.canDownload;
      fileName.value = row.fileName;
      items.value = [
        { label: "合同名称", value: row.fileName },
        { label: "申请份数", value: row.copies },
        {
          label: "领取方式",
          value:
            row.deliveryMethod === "express"
              ? "快递"
              : row.deliveryMethod === "pickup"
                ? "分所自取"
                : "",
        },
        ...(row.deliveryMethod === "express"
          ? [
              { label: "收件人", value: row.recipientName },
              { label: "联系电话", value: row.recipientPhone },
              { label: "收件地址", value: row.recipientAddress },
            ]
          : [{ label: "自取地点", value: row.pickupLocation }]),
        { label: "申请人", value: row.applicantName },
        { label: "申请时间", value: dateTime(row.appliedAt) },
        { label: "备注", value: row.remark },
      ];
    } else if (type.value === "letter") {
      const row = await getCaseLetter(recordId.value);
      if (current !== invocation) return;
      if (row.caseId !== caseId.value)
        throw new Error("application-case-mismatch");
      applyCommon(row);
      status.value = row.letterStatus;
      const contentItems = formatLetterContent(row.letterType, row.content);
      items.value = [
        { label: "函件名称", value: row.letterTitle },
        { label: "函件类型", value: row.letterType },
        ...(contentItems.length
          ? contentItems
          : [{ label: "收件方", value: row.recipientName }]),
        { label: "函件份数", value: row.copies },
        {
          label: "取件方式",
          value:
            row.deliveryMethod === "express"
              ? "快递"
              : row.deliveryMethod === "pickup"
                ? "自取"
                : "",
        },
        ...(row.deliveryMethod === "express"
          ? [
              { label: "快递收件人", value: row.deliveryRecipientName },
              { label: "快递联系电话", value: row.deliveryRecipientPhone },
              { label: "快递收件地址", value: row.deliveryRecipientAddress },
            ]
          : row.deliveryMethod === "pickup"
            ? [{ label: "取件地点", value: row.pickupLocation }]
            : []),
        { label: "备注信息", value: row.remark },
        { label: "申请人", value: row.applicantName },
        { label: "申请时间", value: dateTime(row.appliedAt) },
      ];
    } else {
      const row = await getCaseInvoiceApplication(recordId.value);
      if (current !== invocation) return;
      if (row.caseId !== caseId.value)
        throw new Error("application-case-mismatch");
      applyCommon(row);
      status.value = row.invoiceStatus;
      invoiceIssue.invoiceNumber = row.invoiceNumber ?? "";
      invoiceIssue.ticketType =
        row.ticketType === "personal"
          ? "personal"
          : ["company", "enterprise", "unit"].includes(row.ticketType ?? "")
            ? "company"
            : undefined;
      invoiceIssue.issuedAt = row.issuedAt?.replace("T", " ") || undefined;
      invoiceSupplement.value = {
        paid: row.paid ?? undefined,
        payer: row.payer,
        paidAt: row.paidAt,
        email: row.email,
        contractId: row.contractId,
        receiptIds: row.receiptIds ?? [],
        collectionMethod: row.collectionMethod,
        pickupLocation: row.pickupLocation,
        recipientName: row.recipientName,
        recipientPhone: row.recipientPhone,
        province: row.province,
        city: row.city,
        district: row.district,
        detailAddress: row.detailAddress,
        postalCode: row.postalCode,
      };
      if (canReview.value) {
        const options = await getCaseInvoiceReviewOptions(row.id);
        if (current !== invocation) return;
        invoiceOptions.value = options;
        initializeReviewAddress(row);
      }
      allocationRows.value = row.allocations ?? [];
      canConfirmAllocation.value =
        !!row.canConfirmAllocation && !readOnly.value;
      canResubmitAllocation.value =
        !!row.canResubmitAllocation && !readOnly.value;
      allocationMode.value = row.allocationMode ?? "ratio";
      invoiceAmount.value = Number(row.invoiceAmount);
      canDownload.value = !!row.canDownload;
      fileName.value = row.invoiceFileName || "案件发票";
      items.value = [
        { label: "发票抬头", value: row.invoiceTitle },
        {
          label: "开票金额（元）",
          value: formatAmount(row.invoiceAmount),
        },
        { label: "发票号码", value: row.invoiceNumber ?? "" },
        { label: "票据类型", value: ticketTypeLabel(row.ticketType) },
        { label: "开票时间", value: dateTime(row.issuedAt) ?? "" },
        { label: "身份证号 / 税务登记号", value: row.identityNumber },
        { label: "一般纳税人", value: row.generalTaxpayer },
        { label: "联系地址", value: row.contactAddress },
        { label: "联系电话", value: row.contactPhone },
        { label: "服务项目", value: row.serviceItem },
        { label: "数量", value: row.quantity },
        { label: "单位", value: row.unit },
        { label: "规格型号", value: row.specification },
        { label: "是否已缴款", value: row.paid },
        { label: "付款人", value: row.payer },
        { label: "付款时间", value: row.paidAt },
        { label: "邮箱", value: row.email },
        { label: "关联合同", value: invoiceOptions.value?.contracts.find((contract) => contract.id === row.contractId)?.name ?? row.contractId },
        {
          label: "取件方式",
          value:
            row.collectionMethod === "courier"
              ? "快递"
              : row.collectionMethod === "pickup"
                ? "自取"
                : "",
        },
        ...(row.collectionMethod === "courier"
          ? [
              { label: "收件人", value: row.recipientName },
              { label: "收件电话", value: row.recipientPhone },
              {
                label: "收件地址",
                value: [row.province, row.city, row.district, row.detailAddress]
                  .filter(Boolean)
                  .join(" "),
              },
            ]
          : [{ label: "取件地点", value: row.pickupLocation }]),
        { label: "备注", value: row.remark },
        { label: "财务附言", value: row.financeRemark },
        { label: "申请人", value: row.applicantName },
        { label: "申请时间", value: dateTime(row.appliedAt) },
      ];
    }
  } catch {
    if (current === invocation) failed.value = true;
  } finally {
    if (current === invocation) loading.value = false;
  }
}
function open(
  value: ReviewType,
  id: string,
  context: {
    caseId: string;
    caseTitle?: string;
    readOnly?: boolean;
    legacyFinance?: boolean;
  },
) {
  if (submitting.value || downloading.value) return;
  type.value = value;
  recordId.value = id;
  caseId.value = context.caseId;
  caseTitle.value = context.caseTitle || "";
  readOnly.value = !!context.readOnly;
  legacyFinance.value = !!context.legacyFinance;
  financeTransaction.value = undefined;
  items.value = [];
  reviewItems.value = [];
  allocationRows.value = [];
  canConfirmAllocation.value = false;
  canResubmitAllocation.value = false;
  invoiceIssue.invoiceNumber = "";
  invoiceIssue.ticketType = undefined;
  invoiceIssue.issuedAt = undefined;
  invoiceFile.value = undefined;
  invoiceSupplement.value = {};
  invoiceOptions.value = undefined;
  status.value = "";
  comment.value = "";
  drawer.setState({ title: `${titles[value]}记录` }).open();
  void load();
}
async function handleReview(result: "approve" | "reject") {
  if (loading.value || failed.value || submitting.value || !canReview.value)
    return;
  if (result === "reject" && !comment.value.trim()) {
    message.warning("请填写不通过原因");
    return;
  }
  const issueFields =
    type.value === "invoice" && result === "approve"
      ? invoiceIssueFields()
      : undefined;
  if (type.value === "invoice" && result === "approve" && !issueFields) return;
  if (type.value === "invoice" && result === "approve" && supplementForm.value?.validate() === false) return;
  if (type.value === "invoice" && result === "approve" && !invoiceFile.value) {
    message.warning("审核通过前请上传电子发票");
    return;
  }
  submitting.value = true;
  drawer.lock();
  emit("busy", true);
  try {
    if (isFinanceReviewType(type.value)) {
      await reviewCaseFinanceTransaction({
        caseId: caseId.value,
        transactionId: recordId.value,
        revision: revision.value,
        result,
        comment: comment.value.trim() || undefined,
      });
    } else if (type.value === "invoice") {
      await reviewCaseInvoiceApplication({
        id: recordId.value,
        revision: revision.value,
        result,
        comment: comment.value.trim() || undefined,
        ...issueFields,
        ...(result === "approve" ? {
          ...invoiceSupplement.value,
          receiptIds: invoiceSupplement.value.paid === true ? invoiceSupplement.value.receiptIds ?? [] : [],
          email: invoiceSupplement.value.email?.trim() || undefined,
          payer: invoiceSupplement.value.payer?.trim() || undefined,
          pickupLocation: invoiceSupplement.value.pickupLocation?.trim() || undefined,
        } : {}),
      }, result === "approve" ? invoiceFile.value : undefined);
    } else {
      await reviewCaseApplication(type.value, {
        id: recordId.value,
        revision: revision.value,
        result,
        comment: comment.value.trim() || undefined,
      });
    }
    const confirmedReceipt =
      financeTransaction.value?.transactionType === "receipt" &&
      result === "approve";
    message.success(
      confirmedReceipt
        ? "已确认收款并入账"
        : result === "approve"
          ? "审核已通过"
          : "申请已退回",
    );
    await load();
    emit("saved");
  } catch {
    // 发票审核失败时保留已填信息和文件，错误原因由请求层统一提示。
    if (type.value !== "invoice" || result !== "approve") {
      await load();
    }
  } finally {
    drawer.unlock();
    submitting.value = false;
    emit("busy", false);
  }
}
async function handleAllocationConfirmation(result: "agreed" | "rejected") {
  const allocation = allocationRows.value.find((item) => item.canConfirm);
  if (
    loading.value ||
    failed.value ||
    submitting.value ||
    !canConfirmAllocation.value ||
    !allocation?.id
  )
    return;
  if (result === "rejected" && !comment.value.trim()) {
    message.warning("请填写拒绝分配原因");
    return;
  }
  submitting.value = true;
  drawer.lock();
  emit("busy", true);
  try {
    await confirmCaseInvoiceAllocation({
      id: allocation.id,
      result,
      comment: comment.value.trim() || undefined,
    });
    message.success(result === "agreed" ? "已确认发票分配" : "分配已退回主办律师");
    await load();
    emit("saved");
  } catch {
    await load();
  } finally {
    drawer.unlock();
    submitting.value = false;
    emit("busy", false);
  }
}
async function handleAllocationResubmit() {
  if (loading.value || failed.value || submitting.value || !canResubmitAllocation.value) return;
  const allocations = allocationAdjustmentForm.value?.getAllocations();
  if (!allocations) return;
  submitting.value = true;
  drawer.lock();
  emit("busy", true);
  try {
    await resubmitCaseInvoiceAllocation({
      id: recordId.value,
      revision: revision.value,
      allocationMode: allocationMode.value,
      allocations,
    });
    message.success("已重新提交发票分配");
    await load();
    emit("saved");
  } catch {
    await load();
  } finally {
    drawer.unlock();
    submitting.value = false;
    emit("busy", false);
  }
}
async function handleDownload() {
  if (downloading.value || !canDownload.value) return;
  downloading.value = true;
  try {
    if (type.value === "invoice") {
      await downloadFileFromBlob({
        source: await downloadCaseInvoice(recordId.value),
        fileName: fileName.value,
      });
      return;
    }
    await downloadFileFromBlob({
      source: await downloadCaseContractApplication(recordId.value),
      fileName: fileName.value,
    });
  } finally {
    downloading.value = false;
  }
}
defineExpose({ open });
</script>

<template>
  <Drawer>
    <Spin v-if="loading" class="loading" />
    <Alert
      v-else-if="failed"
      type="error"
      message="申请记录加载失败，请重试"
      show-icon
    >
      <template #action
        ><Button type="link" @click="load">重试</Button></template
      >
    </Alert>
    <div v-else class="review-content">
      <h3 class="case-title">{{ caseTitle }}</h3>
      <Tag :color="statusColor">{{ statusLabel }}</Tag>
      <Descriptions bordered :column="1" size="small">
        <DescriptionsItem
          v-for="item in items"
          :key="item.label"
          :label="item.label"
          >{{
            typeof item.value === "boolean"
              ? item.value
                ? "是"
                : "否"
              : item.value
          }}</DescriptionsItem
        >
        <DescriptionsItem
          v-for="item in reviewItems"
          :key="item.label"
          :label="item.label"
          >{{ item.value }}</DescriptionsItem
        >
      </Descriptions>
      <section
        v-if="type === 'invoice' && allocationRows.length"
        class="allocations"
      >
        <h4>发票分配</h4>
        <div
          v-for="allocation in allocationRows"
          :key="allocation.id"
          class="allocation-row"
        >
          <strong
            >{{
              invoiceAllocationRoles[allocation.subjectType ?? ""] ||
              "其他"
            }}：{{ allocation.subjectName }}</strong
          >
          <span v-if="allocation.allocationRatio != null"
            >{{ allocation.allocationRatio }}%</span
          >
          <span v-if="allocation.allocationAmount != null"
            >分配金额 {{ formatAmount(allocation.allocationAmount) }} 元</span
          >
          <span v-if="allocation.payableTotal != null"
            >应付总额 {{ formatAmount(allocation.payableTotal) }} 元</span
          >
          <span v-if="allocation.reservePayable != null"
            >应付预留款 {{ formatAmount(allocation.reservePayable) }} 元</span
          >
          <span v-if="allocation.paidTotal != null"
            >已付总额 {{ formatAmount(allocation.paidTotal) }} 元</span
          >
          <span v-if="allocation.reservePaid != null"
            >已付预留款 {{ formatAmount(allocation.reservePaid) }} 元</span
          >
          <Tag
            :color="
              allocation.consentStatus === 'agreed'
                ? 'success'
                : allocation.consentStatus === 'rejected'
                  ? 'error'
                  : allocationReturned ? 'default' : 'processing'
            "
          >
            {{
              allocation.consentStatus === "agreed"
                ? allocation.subjectType === 'lead_lawyer' ? '已自动同意' : '已同意'
                : allocation.consentStatus === "rejected"
                  ? "已拒绝"
                  : allocationReturned ? '已取消确认' : '待确认'
            }}
          </Tag>
          <span v-if="allocation.consentComment"
            >确认意见 {{ allocation.consentComment }}</span
          >
        </div>
      </section>
      <CaseInvoiceAllocationAdjustmentForm
        v-if="canResubmitAllocation"
        ref="allocationAdjustmentForm"
        :allocations="allocationRows"
        :allocation-mode="allocationMode"
        :invoice-amount="invoiceAmount"
        :disabled="submitting"
      />
      <Alert
        v-if="canReview && financeTransaction?.transactionType === 'receipt'"
        type="info"
        show-icon
        message="确认款项已到账后再确认收款，确认后计入案件财务信息。"
      />
      <section v-if="canReviewInvoice" class="invoice-issue-form">
        <Alert
          type="info"
          show-icon
          message="审核通过时须填写开票信息并上传电子发票；退回申请无需填写。"
        />
        <FormItem label="发票号码（通过时必填）">
          <Input
            v-model:value="invoiceIssue.invoiceNumber"
            :maxlength="100"
            :disabled="submitting"
            placeholder="请输入发票号码"
          />
        </FormItem>
        <FormItem label="票据类型（通过时必填）">
          <Select
            v-model:value="invoiceIssue.ticketType"
            :disabled="submitting"
            placeholder="请选择票据类型"
            :options="[
              { label: '个人', value: 'personal' },
              { label: '单位', value: 'company' },
            ]"
          />
        </FormItem>
        <FormItem label="开票时间（通过时必填）">
          <DatePicker
            v-model:value="invoiceIssue.issuedAt"
            show-time
            value-format="YYYY-MM-DD HH:mm:ss"
            format="YYYY-MM-DD HH:mm:ss"
            :disabled="submitting"
            class="full-width"
          />
        </FormItem>
        <FormItem label="电子发票（通过时必传）">
          <div class="invoice-file-picker">
            <Upload :show-upload-list="false" :before-upload="selectInvoiceFile" :disabled="submitting">
              <Button :disabled="submitting"><UploadOutlined />选择发票文件</Button>
            </Upload>
            <span class="invoice-file-name">{{ invoiceFile?.name || "未选择发票文件" }}</span>
            <Button v-if="invoiceFile" type="link" :disabled="submitting" @click="invoiceFile = undefined">移除</Button>
          </div>
        </FormItem>
        <CaseInvoiceSupplementForm
          ref="supplementForm" v-model="invoiceSupplement" :contracts="invoiceOptions?.contracts"
          :receipts="invoiceOptions?.unlinkedReceipts" :allow-receipt-selection="false" :disabled="submitting"
        >
          <template #courier>
            <FormItem label="寄送至" required>
              <Radio.Group
                v-if="reviewAddresses.length"
                :value="selectedReviewAddressId"
                class="review-address-list"
                :disabled="submitting || savingReviewAddress"
                @change="handleReviewAddressSelect($event.target.value)"
              >
                <div
                  v-for="address in reviewAddresses"
                  :key="address.id"
                  class="review-address-card"
                  :class="{ 'review-address-card-selected': selectedReviewAddressId === address.id }"
                >
                  <Radio :value="address.id" class="review-address-option">
                    <span class="review-address-info">
                      <span class="review-address-header">
                        <strong>{{ address.recipientName }}</strong>
                        <span class="review-address-phone">{{ address.recipientPhone }}</span>
                        <Tag v-if="address.defaultFlag" color="blue" class="review-default-address">默认地址</Tag>
                      </span>
                      <span class="review-address-text">{{ reviewAddressSummary(address) }}</span>
                    </span>
                  </Radio>
                  <Button
                    v-if="selectedReviewAddressId === address.id"
                    type="link"
                    class="review-address-action"
                    :disabled="submitting || savingReviewAddress"
                    @click="handleReviewAddressOpen()"
                  >修改</Button>
                </div>
              </Radio.Group>
              <div v-else class="review-empty-address">暂无收件地址</div>
              <Button
                type="dashed"
                block
                class="review-address-add"
                :disabled="submitting || savingReviewAddress"
                @click="handleReviewAddressOpen(true)"
              >
                <PlusOutlined /> 新增地址
              </Button>
            </FormItem>
          </template>
        </CaseInvoiceSupplementForm>
      </section>
      <Alert
        v-if="canConfirmAllocation"
        type="info"
        show-icon
        message="请确认本人的发票分配比例或金额。"
      />
      <FormItem
        v-if="canReview"
        :label="
          financeTransaction && financeTransaction.transactionType !== 'receipt'
            ? '退回原因（退回时必填）'
            : '审核意见（不通过时必填）'
        "
      >
        <Input.TextArea
          v-model:value="comment"
          :rows="4"
          :maxlength="2000"
          show-count
          :disabled="submitting"
          class="textarea-count"
          :placeholder="
            financeTransaction && financeTransaction.transactionType !== 'receipt'
              ? '请输入退回原因'
              : '请输入审核意见'
          "
        />
      </FormItem>
      <FormItem v-if="canConfirmAllocation" label="确认意见（拒绝时必填）">
        <Input.TextArea
          v-model:value="comment"
          :rows="4"
          :maxlength="1000"
          show-count
          :disabled="submitting"
          class="textarea-count"
          placeholder="请输入确认意见"
        />
      </FormItem>
    </div>
    <template #append-footer>
      <Button
        v-if="canDownload && !failed && !loading"
        type="primary"
        ghost
        :loading="downloading"
        @click="handleDownload"
        >{{ type === 'invoice' ? '下载发票' : '下载合同' }}</Button
      >
      <template v-if="canReview && !failed && !loading">
        <Button
          type="primary"
          :loading="submitting"
          @click="handleReview('approve')"
          >{{
            financeTransaction?.transactionType === "receipt"
              ? "确认收款"
              : "审核通过"
          }}</Button
        >
        <Button
          v-if="financeTransaction?.transactionType !== 'receipt'"
          danger
          :disabled="submitting"
          @click="handleReview('reject')"
          >{{
            financeTransaction && financeTransaction.transactionType !== "receipt"
              ? "退回申请"
              : "不通过"
          }}</Button
        >
      </template>
      <template v-if="canConfirmAllocation && !failed && !loading">
        <Button
          type="primary"
          :loading="submitting"
          @click="handleAllocationConfirmation('agreed')"
          >同意分配</Button
        >
        <Button
          danger
          :disabled="submitting"
          @click="handleAllocationConfirmation('rejected')"
          >拒绝分配</Button
        >
      </template>
      <Button
        v-if="canResubmitAllocation && !failed && !loading"
        type="primary"
        :loading="submitting"
        @click="handleAllocationResubmit"
      >调整后提交</Button>
    </template>
    <AddressDrawer>
      <Form :label-col="{ span: 6 }" :wrapper-col="{ span: 18 }" class="review-address-form">
        <FormItem label="默认地址">
          <Radio.Group v-model:value="reviewAddressDraft.defaultFlag" :disabled="submitting || savingReviewAddress">
            <Radio :value="false">否</Radio><Radio :value="true">是</Radio>
          </Radio.Group>
        </FormItem>
        <FormItem label="收件人" required>
          <Input v-model:value="reviewAddressDraft.recipientName" :disabled="submitting || savingReviewAddress" placeholder="请输入" />
        </FormItem>
        <FormItem label="手机号" required>
          <Input v-model:value="reviewAddressDraft.recipientPhone" :maxlength="11" :disabled="submitting || savingReviewAddress" placeholder="请输入" />
        </FormItem>
        <FormItem label="省/市/区" required>
          <div class="review-region-inputs">
            <Input v-model:value="reviewAddressDraft.province" :disabled="submitting || savingReviewAddress" placeholder="省份" />
            <Input v-model:value="reviewAddressDraft.city" :disabled="submitting || savingReviewAddress" placeholder="城市" />
            <Input v-model:value="reviewAddressDraft.district" :disabled="submitting || savingReviewAddress" placeholder="区县" />
          </div>
        </FormItem>
        <FormItem label="详细地址" required>
          <Input v-model:value="reviewAddressDraft.detailAddress" :disabled="submitting || savingReviewAddress" placeholder="请输入" />
        </FormItem>
        <FormItem label="邮政编码">
          <Input v-model:value="reviewAddressDraft.postalCode" :maxlength="10" :disabled="submitting || savingReviewAddress" placeholder="请输入" />
        </FormItem>
      </Form>
    </AddressDrawer>
  </Drawer>
</template>

<style scoped>
.review-content {
  display: grid;
  gap: 20px;
  width: 100%;
  max-width: 760px;
  margin: 0 auto;
  padding: 16px 4px;
  overflow-wrap: anywhere;
}
.case-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  text-align: left;
  overflow-wrap: anywhere;
}
.review-content > .ant-tag {
  justify-self: start;
}
.allocations {
  display: grid;
  gap: 10px;
}
.invoice-issue-form {
  display: grid;
  gap: 4px;
}
.invoice-file-picker {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.invoice-file-name {
  min-width: 0;
  overflow-wrap: anywhere;
  color: hsl(var(--muted-foreground));
}
.allocations h4 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}
.allocation-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 16px;
  padding: 12px;
  border: 1px solid hsl(var(--border));
  border-radius: 6px;
}
.allocation-row > span:last-child {
  overflow-wrap: anywhere;
}
.review-content :deep(.ant-descriptions-item-label) {
  width: 144px;
}
.textarea-count {
  display: flow-root;
}
.full-width {
  width: 100%;
}
.review-address-form {
  width: 100%;
  max-width: 760px;
  margin: 0 auto;
  padding: 16px 4px;
}
.review-address-list {
  display: grid;
  width: 100%;
  gap: 10px;
}
.review-address-card {
  display: flex;
  align-items: flex-start;
  width: 100%;
  gap: 8px;
  padding: 12px;
  border: 1px solid hsl(var(--border));
  border-radius: 6px;
}
.review-address-card-selected {
  border-color: hsl(var(--primary));
}
.review-address-option {
  display: flex;
  flex: 1;
  align-items: flex-start;
  min-width: 0;
  margin-inline-end: 0;
  white-space: normal;
}
.review-address-option :deep(> span:last-child) {
  flex: 1;
  min-width: 0;
}
.review-address-info {
  display: grid;
  gap: 6px;
  min-width: 0;
  overflow-wrap: anywhere;
}
.review-address-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 12px;
}
.review-address-phone,
.review-empty-address {
  color: hsl(var(--muted-foreground));
}
.review-default-address {
  margin-inline-end: 0;
}
.review-address-action {
  flex-shrink: 0;
  padding: 0;
  height: auto;
}
.review-address-add {
  margin-top: 12px;
}
.review-address-text {
  overflow-wrap: anywhere;
}
.review-region-inputs {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  width: 100%;
}
.loading {
  display: block;
  padding: 40px;
}
@media (max-width: 600px) {
  .review-region-inputs {
    grid-template-columns: 1fr;
  }
}
</style>
