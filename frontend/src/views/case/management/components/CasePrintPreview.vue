<script setup lang="ts">
import type { CaseDetail, CaseIntakeDetail, CaseLifecycleDetail } from '#/api/case/management';

import { nextTick, onBeforeUnmount, ref } from 'vue';
import { PrinterOutlined } from '@ant-design/icons-vue';
import { useVbenDrawer } from '@vben/common-ui';
import { Alert, Button } from 'ant-design-vue';

import CasePrintTemplate from './CasePrintTemplate.vue';

interface PrintPayload {
  detail: CaseDetail;
  intake?: CaseIntakeDetail;
  lifecycle?: CaseLifecycleDetail;
  finance?: {
    summary?: {
      feeMethod?: string | null;
      cumulativeReceivable?: number | null;
      cumulativeReceived?: number | null;
      supplement?: string | null;
    } | null;
  };
}
const printing = ref(false);
const error = ref('');
const payload = ref<PrintPayload>();
const printContent = ref<HTMLElement>();
let printFrame: HTMLIFrameElement | undefined;
let cleanupTimer: ReturnType<typeof setTimeout> | undefined;
const [Drawer, drawer] = useVbenDrawer({
  title: '案件导出',
  zIndex: 1100,
  class: 'w-full md:w-[50vw]! md:max-w-none!',
  contentClass: 'flex min-h-0 flex-col overflow-hidden! p-4 sm:p-6',
  footerClass: 'px-4 py-3 sm:px-6',
  showCancelButton: false,
  showConfirmButton: false,
  closeOnClickModal: true,
  onBeforeClose: () => !printing.value,
  onOpenChange: (isOpen) => {
    if (!isOpen) cleanup();
  },
});

function open(value: PrintPayload) {
  if (printing.value) return;
  payload.value = value;
  error.value = '';
  drawer.open();
}
function cleanup() {
  if (cleanupTimer) clearTimeout(cleanupTimer);
  cleanupTimer = undefined;
  printFrame?.remove();
  printFrame = undefined;
  printing.value = false;
  drawer.unlock();
}

/** 仅复制打印单到独立文档，避免工作台导航、抽屉高度和固定工具栏影响分页。 */
async function handlePrint() {
  if (printing.value || !payload.value) return;
  error.value = '';
  if (typeof document === 'undefined' || typeof window === 'undefined') return;
  printing.value = true;
  drawer.lock();
  try {
    await nextTick();
    const sheet = printContent.value?.querySelector('.case-print-sheet');
    if (!sheet) throw new Error('print-content-missing');
    const frame = document.createElement('iframe');
    printFrame = frame;
    frame.title = '案件打印文档';
    frame.setAttribute('aria-hidden', 'true');
    frame.tabIndex = -1;
    Object.assign(frame.style, { position: 'fixed', left: '-10000px', top: '0', width: '210mm', height: '297mm', border: '0' });
    document.body.append(frame);
    const target = frame.contentDocument;
    const printWindow = frame.contentWindow;
    if (!target || !printWindow) throw new Error('print-window-unavailable');
    target.open();
    target.write('<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"></head><body></body></html>');
    target.close();
    target.title = `案件导出-${payload.value.detail.record.caseNo}`;
    const stylesReady: Promise<void>[] = [];
    for (const node of document.querySelectorAll('style, link[rel="stylesheet"]')) {
      if (node instanceof HTMLLinkElement) {
        const link = target.createElement('link');
        link.rel = 'stylesheet';
        link.href = node.href;
        stylesReady.push(new Promise((resolve) => {
          link.onload = () => resolve();
          link.onerror = () => resolve();
        }));
        target.head.append(link);
      } else {
        target.head.append(node.cloneNode(true));
      }
    }
    const printStyle = target.createElement('style');
    printStyle.textContent = '@page{size:A4;margin:12mm}html,body{margin:0;padding:0;background:#fff;color:#222;-webkit-print-color-adjust:exact;print-color-adjust:exact}';
    target.head.append(printStyle);
    target.body.append(sheet.cloneNode(true));
    let styleTimer: ReturnType<typeof setTimeout> | undefined;
    try {
      await Promise.race([
        Promise.all(stylesReady).then(() => target.fonts.ready),
        new Promise<void>((resolve) => { styleTimer = setTimeout(resolve, 5000); }),
      ]);
    } finally {
      clearTimeout(styleTimer);
    }
    if (printFrame !== frame) return;
    printWindow.addEventListener('afterprint', cleanup, { once: true });
    // 部分浏览器不会发 afterprint；保留文档一分钟让异步打印完成后再清理。
    cleanupTimer = setTimeout(cleanup, 60_000);
    printWindow.focus();
    printWindow.print();
  } catch {
    cleanup();
    error.value = '无法打开打印，请重试或检查浏览器打印设置';
  }
}
onBeforeUnmount(cleanup);
defineExpose({ open });
</script>

<template>
  <Drawer>
    <div class="print-preview">
      <Alert v-if="error" type="error" :message="error" show-icon />
      <div ref="printContent" class="print-scroll" tabindex="0" role="region" aria-label="案件打印预览">
        <CasePrintTemplate v-if="payload" v-bind="payload" />
      </div>
    </div>
    <template #footer>
      <Button :disabled="printing" @click="drawer.close()">关闭</Button>
      <Button type="primary" :loading="printing" :disabled="!payload" @click="handlePrint">
        <template #icon><PrinterOutlined /></template>
        打印
      </Button>
    </template>
  </Drawer>
</template>

<style scoped>
.print-preview { display: flex; flex: 1; flex-direction: column; gap: 12px; min-height: 0; }
.print-scroll { flex: 1; min-height: 0; overflow: auto; border: 1px solid hsl(var(--border)); background: #fff; }
.print-scroll:focus-visible { outline: 2px solid hsl(var(--primary)); outline-offset: -2px; }
.print-scroll :deep(.case-print-sheet) { min-width: 640px; }
</style>
