<script setup lang="ts">
import type {
  CaseInvoiceRecord,
  UpdateCaseInvoiceIssueRequest,
} from "#/api/case/finance";

import { reactive, ref } from "vue";
import {
  Alert,
  Button,
  DatePicker,
  Drawer,
  Form,
  FormItem,
  Input,
  Select,
  message,
} from "ant-design-vue";

import { updateCaseInvoiceIssue } from "#/api/case/finance";

const props = defineProps<{ caseId: string }>();
const emit = defineEmits<{ saved: []; busy: [value: boolean] }>();

const open = ref(false);
const saving = ref(false);
const invoice = ref<CaseInvoiceRecord>();
const form = reactive({
  invoiceNumber: "",
  ticketType: undefined as "personal" | "company" | undefined,
  issuedAt: undefined as string | undefined,
});

function show(record: CaseInvoiceRecord) {
  if (!record.canEditIssueInfo) return;
  if (record.caseId && record.caseId !== props.caseId) return;
  if (record.revision == null) {
    message.warning("发票版本信息缺失，请刷新后重试");
    return;
  }
  invoice.value = record;
  form.invoiceNumber = record.invoiceNumber ?? "";
  form.ticketType =
    record.ticketType === "personal"
      ? "personal"
      : ["company", "enterprise", "unit"].includes(record.ticketType ?? "")
        ? "company"
        : undefined;
  form.issuedAt = record.issuedAt?.replace("T", " ") ?? undefined;
  open.value = true;
}

async function save() {
  const revision = invoice.value?.revision;
  if (saving.value || !invoice.value || revision == null) return;
  const invoiceNumber = form.invoiceNumber.trim();
  if (!invoiceNumber || !form.ticketType || !form.issuedAt) {
    message.warning("请填写发票号码、票据类型和开票时间");
    return;
  }
  saving.value = true;
  emit("busy", true);
  try {
    const request: UpdateCaseInvoiceIssueRequest = {
      id: invoice.value.id,
      revision,
      invoiceNumber,
      ticketType: form.ticketType,
      issuedAt: form.issuedAt,
    };
    await updateCaseInvoiceIssue(request);
    message.success("开票信息已保存");
    open.value = false;
    emit("saved");
  } catch {
    message.error("开票信息保存失败，请刷新后重试");
  } finally {
    saving.value = false;
    emit("busy", false);
  }
}

defineExpose({ open: show });
</script>

<template>
  <Drawer
    v-model:open="open"
    title="维护开票信息"
    placement="right"
    :width="560"
    :mask-style="{ zIndex: 1200 }"
    :mask-closable="!saving"
    :keyboard="!saving"
    :closable="!saving"
    :z-index="1300"
    :root-style="{ zIndex: 1300 }"
  >
    <div v-if="invoice" class="issue-content">
      <Alert
        type="info"
        show-icon
        message="此操作仅维护开票信息，不会修改发票申请内容。"
      />
      <div class="invoice-context">
        <span>发票抬头</span>
        <strong>{{ invoice.invoiceTitle }}</strong>
        <span>开票金额</span>
        <strong>¥ {{ Number(invoice.invoiceAmount).toFixed(2) }}</strong>
      </div>
      <Form layout="vertical" class="issue-form">
        <FormItem label="发票号码" required>
          <Input
            v-model:value="form.invoiceNumber"
            :maxlength="100"
            :disabled="saving"
            placeholder="请输入发票号码"
          />
        </FormItem>
        <FormItem label="票据类型" required>
          <Select
            v-model:value="form.ticketType"
            :disabled="saving"
            placeholder="请选择票据类型"
            :options="[
              { label: '个人', value: 'personal' },
              { label: '单位', value: 'company' },
            ]"
          />
        </FormItem>
        <FormItem label="开票时间" required>
          <DatePicker
            v-model:value="form.issuedAt"
            show-time
            value-format="YYYY-MM-DD HH:mm:ss"
            format="YYYY-MM-DD HH:mm:ss"
            :disabled="saving"
            class="full-width"
          />
        </FormItem>
      </Form>
    </div>
    <template #footer>
      <div class="issue-footer">
        <Button :disabled="saving" @click="open = false">取消</Button>
        <Button type="primary" :loading="saving" @click="save">保存</Button>
      </div>
    </template>
  </Drawer>
</template>

<style scoped>
.issue-content {
  display: grid;
  gap: 20px;
}
.invoice-context {
  display: grid;
  grid-template-columns: 110px minmax(0, 1fr);
  gap: 12px 16px;
  padding: 16px;
  border: 1px solid hsl(var(--border));
  border-radius: 8px;
  background: hsl(var(--muted) / 0.25);
}
.invoice-context span {
  color: hsl(var(--muted-foreground));
}
.invoice-context strong {
  min-width: 0;
  overflow-wrap: anywhere;
  font-weight: 500;
}
.issue-form {
  padding-top: 4px;
}
.full-width {
  width: 100%;
}
.issue-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
@media (max-width: 600px) {
  .invoice-context {
    grid-template-columns: 1fr;
    gap: 4px;
  }
  .invoice-context strong {
    margin-bottom: 8px;
  }
}
</style>
