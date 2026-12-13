package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lawoffice.casefile.constant.CaseFinanceRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseFinanceSummary;
import com.lawoffice.casefile.entity.CaseFinanceTransaction;
import com.lawoffice.casefile.entity.CaseIntakeFee;
import com.lawoffice.casefile.entity.CaseInvoice;
import com.lawoffice.casefile.entity.CaseInvoiceAllocation;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseUserRelation;
import com.lawoffice.casefile.mapper.*;
import com.lawoffice.casefile.req.CaseFinanceRequest;
import com.lawoffice.casefile.service.*;
import com.lawoffice.casefile.service.impl.CaseFinanceServiceImpl;
import com.lawoffice.casefile.vo.CaseInvoiceAllocationVO;
import com.lawoffice.casefile.vo.CaseInvoiceVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.service.IUserService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CaseFinanceServiceTest {
    private static final String CASE_ID = "case-a";
    private static final String RECEIPT_ID = "receipt-a";
    private static final String TENANT_ID = "tenant-a";
    private final RequestContext handler = RequestContext.builder()
            .tenantId(TENANT_ID).userId("handler").username("handler").build();
    private final RequestContext finance = RequestContext.builder()
            .tenantId(TENANT_ID).userId("finance").username("finance").build();

    private final ICaseAccessService access = mock(ICaseAccessService.class);
    private final ICaseReviewAccessService roles = mock(ICaseReviewAccessService.class);
    private final IUserService users = mock(IUserService.class);
    private final ICaseInvoiceService invoiceService = mock(ICaseInvoiceService.class);
    private final ICaseFinanceNotificationService notifications = mock(ICaseFinanceNotificationService.class);
    private final CaseFinanceTransactionMapper transactions = mock(CaseFinanceTransactionMapper.class);
    private final CaseFinanceSummaryMapper summaries = mock(CaseFinanceSummaryMapper.class);
    private final CaseIntakeFeeMapper intakeFees = mock(CaseIntakeFeeMapper.class);
    private final CaseInvoiceMapper invoices = mock(CaseInvoiceMapper.class);
    private final CaseInvoiceAllocationMapper allocations = mock(CaseInvoiceAllocationMapper.class);
    private final CaseBusinessActionMapper actions = mock(CaseBusinessActionMapper.class);
    private final CaseRecordMapper records = mock(CaseRecordMapper.class);
    private final CaseUserRelationMapper members = mock(CaseUserRelationMapper.class);
    private final CaseFinanceServiceImpl service = new CaseFinanceServiceImpl(access, roles, users,
            invoiceService, notifications, transactions, summaries, intakeFees,
            mock(CaseIntakeClientMapper.class), invoices, allocations,
            actions, records, members);

    @BeforeAll
    static void initializeCaseMapperMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "test");
        assistant.setCurrentNamespace(CaseRecordMapper.class.getName());
        TableInfoHelper.initTableInfo(assistant, CaseRecord.class);
        TableInfoHelper.initTableInfo(assistant, CaseUserRelation.class);
        TableInfoHelper.initTableInfo(assistant, CaseFinanceSummary.class);
        TableInfoHelper.initTableInfo(assistant, CaseIntakeFee.class);
        TableInfoHelper.initTableInfo(assistant, CaseFinanceTransaction.class);
        TableInfoHelper.initTableInfo(assistant, CaseInvoice.class);
        TableInfoHelper.initTableInfo(assistant, CaseInvoiceAllocation.class);
    }

    @Test
    void shouldRejectReceiptAboveAvailableReceivableIncludingPendingAndConfirmed() {
        when(access.require(CASE_ID, handler, true, null)).thenReturn(caseRecord());
        when(roles.isFinanceManager(handler)).thenReturn(true);
        Permission edit = new Permission();
        edit.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(handler.getUserId())).thenReturn(List.of(edit));
        when(intakeFees.selectOne(any())).thenReturn(intakeFee());
        when(transactions.selectList(any())).thenReturn(List.of(
                receipt(CaseFinanceRules.PENDING, "20.00"), receipt(CaseFinanceRules.CONFIRMED, "30.00")));
        var request = new CaseFinanceRequest.SubmitReceipt(
                CASE_ID, 4L, CaseFinanceRules.RECEIPT, new BigDecimal("50.01"), CaseFinanceRules.LAWYER_FEE,
                null, null, null, null, null, null, null, null, null, null, null, "request-a", null);

        var exception = assertThrows(IllegalArgumentException.class, () -> service.submitReceipt(request, handler));

        assertEquals("本期收款金额不能超过未收及未申请金额", exception.getMessage());
        verifyNoInteractions(notifications, actions, records);
    }

    @Test
    void shouldRejectConfirmationFromSomeoneOtherThanTheFinanceManager() {
        var request = new CaseFinanceRequest.ConfirmReceipt(CASE_ID, 4L, RECEIPT_ID, "approve", null);
        assertThrows(IllegalArgumentException.class, () -> service.confirmReceipt(request, handler));
        verifyNoInteractions(access, transactions, summaries, notifications);
    }

    @Test
    void shouldPostConfirmedReceiptOnlyOnceAndRemoveItFromPending() {
        CaseRecord row = caseRecord();
        CaseFinanceTransaction pendingReceipt = receipt(CaseFinanceRules.PENDING, "80.00");
        AtomicReference<CaseFinanceSummary> savedSummary = new AtomicReference<>();
        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectOne(any())).thenReturn(pendingReceipt);
        when(transactions.selectList(any())).thenReturn(List.of(pendingReceipt));
        when(intakeFees.selectOne(any())).thenReturn(intakeFee());
        when(summaries.selectOne(any())).thenAnswer(invocation -> savedSummary.get());
        when(summaries.insert(any(CaseFinanceSummary.class))).thenAnswer(invocation -> {
            savedSummary.set(invocation.getArgument(0));
            return 1;
        });
        when(records.update(isNull(), any())).thenReturn(1);
        var request = new CaseFinanceRequest.ConfirmReceipt(CASE_ID, 4L, RECEIPT_ID, "approve", null);

        var confirmed = service.confirmReceipt(request, finance);
        var repeated = service.confirmReceipt(request, finance);

        assertTrue(confirmed.getPendingReceipts().isEmpty());
        assertEquals(1, confirmed.getTransactions().size());
        assertEquals(CaseFinanceRules.CONFIRMED, confirmed.getTransactions().get(0).getTransactionStatus());
        assertEquals(finance.getUserId(), confirmed.getTransactions().get(0).getConfirmedBy());
        assertEquals(new BigDecimal("80.00"), confirmed.getSummary().getCumulativeReceived());
        assertEquals(confirmed.getSummary().getCumulativeReceived(), repeated.getSummary().getCumulativeReceived());
        assertEquals(5L, repeated.getRevision());
        verify(transactions).updateById(pendingReceipt);
        verify(summaries).insert(any(CaseFinanceSummary.class));
        verify(notifications).complete(pendingReceipt, finance);
    }

    @Test
    void shouldRejectLegacyReceiptConfirmationForRefundTransaction() {
        CaseRecord row = caseRecord();
        CaseFinanceTransaction refund = receipt(CaseFinanceRules.PENDING, "25.00");
        refund.setTransactionType(CaseFinanceRules.REFUND);
        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectOne(any())).thenReturn(refund);

        var request = new CaseFinanceRequest.LegacyConfirmReceipt(CASE_ID, 4L, RECEIPT_ID);
        var exception = assertThrows(IllegalArgumentException.class, () -> service.confirmReceipt(request, finance));

        assertEquals("收款记录不存在", exception.getMessage());
        verify(transactions, never()).updateById(any(CaseFinanceTransaction.class));
        verifyNoInteractions(notifications, summaries, actions, records);
    }

    @Test
    void shouldKeepApprovedRefundOutsideTotalsUntilActualRefundCompletes() {
        CaseRecord row = caseRecord();
        CaseFinanceTransaction refund = receipt(CaseFinanceRules.PENDING, "25.00");
        refund.setTransactionType(CaseFinanceRules.REFUND);
        refund.setApprovalStatus(CaseFinanceRules.PENDING);
        refund.setSettlementStatus(CaseFinanceRules.SETTLEMENT_PENDING);
        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectOne(any())).thenReturn(refund);
        when(transactions.selectList(any())).thenReturn(List.of(refund));
        when(summaries.selectOne(any())).thenReturn(null);
        when(intakeFees.selectOne(any())).thenReturn(intakeFee());
        when(records.update(isNull(), any())).thenReturn(1);
        when(invoiceService.list(CASE_ID, finance)).thenReturn(List.of());
        var request = new CaseFinanceRequest.ReviewTransaction(CASE_ID, 4L, RECEIPT_ID, "approve", null);

        var result = service.reviewTransaction(request, finance);

        assertEquals(CaseFinanceRules.APPROVED, refund.getApprovalStatus());
        assertEquals(CaseFinanceRules.SETTLEMENT_PENDING, refund.getSettlementStatus());
        assertTrue(result.getTransactions().isEmpty());
        assertEquals(1, result.getApprovedTransactions().size());
        assertEquals(BigDecimal.ZERO, result.getSummary().getCumulativeRefunded());
        verify(summaries, never()).insert(any(CaseFinanceSummary.class));
        verify(notifications).complete(refund, finance);
    }

    @ParameterizedTest
    @ValueSource(strings = {CaseFinanceRules.REFUND, CaseFinanceRules.INVOICE_REFUND})
    void shouldSaveRefundDirectlyAndIncludeItInFinancialTotals(String type) {
        CaseRecord row = caseRecord();
        CaseFinanceTransaction completedReceipt = transaction(CaseFinanceRules.RECEIPT, "100.00",
                CaseFinanceRules.APPROVED, CaseFinanceRules.SETTLEMENT_COMPLETED);
        completedReceipt.setInvoiceId("invoice-a");
        completedReceipt.setVoidAmount(BigDecimal.ZERO);
        CaseInvoice invoice = issuedInvoice("invoice-a", "100.00");
        AtomicReference<CaseFinanceTransaction> savedRefund = new AtomicReference<>();
        AtomicInteger transactionReads = new AtomicInteger();
        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectOne(any())).thenReturn(null);
        when(transactions.selectList(any())).thenAnswer(invocation -> {
            int read = transactionReads.getAndIncrement();
            List<CaseFinanceTransaction> result = new java.util.ArrayList<>(List.of(completedReceipt));
            if (savedRefund.get() != null) result.add(savedRefund.get());
            return result;
        });
        when(transactions.insert(any())).thenAnswer(invocation -> {
            savedRefund.set(invocation.getArgument(0));
            return 1;
        });
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(summaries.selectOne(any())).thenReturn(summary());
        when(invoices.selectList(any())).thenReturn(List.of());
        when(allocations.selectList(any())).thenReturn(List.of());
        when(invoiceService.list(CASE_ID, finance)).thenReturn(List.of());
        when(records.update(isNull(), any())).thenReturn(1);
        var request = new CaseFinanceRequest.SubmitTransaction(CASE_ID, 4L, type,
                new BigDecimal("25.00"), null, "王五", "123456", "开户行", java.time.LocalDateTime.now(),
                null, null, "invoice-a", CaseFinanceRules.INVOICE_REFUND.equals(type)
                ? new BigDecimal("25.00") : null, null, null, null, "退款原因", "refund-request", null);

        var result = service.submitTransaction(request, finance);

        assertEquals(type, savedRefund.get().getTransactionType());
        assertEquals(CaseFinanceRules.CONFIRMED, savedRefund.get().getTransactionStatus());
        assertEquals(CaseFinanceRules.APPROVED, savedRefund.get().getApprovalStatus());
        assertEquals(CaseFinanceRules.SETTLEMENT_COMPLETED, savedRefund.get().getSettlementStatus());
        assertNotNull(savedRefund.get().getOccurredAt());
        assertEquals(finance.getUserId(), savedRefund.get().getConfirmedBy());
        assertTrue(result.getPendingTransactions().isEmpty());
        assertTrue(result.getApprovedTransactions().isEmpty());
        assertTrue(result.getTransactions().stream().anyMatch(item -> type.equals(item.getTransactionType())));
        assertEquals(new BigDecimal("25.00"), result.getSummary().getCumulativeRefunded());
        verify(notifications, never()).send(any(), any(), any());
    }

    @Test
    void shouldSaveReceiptDirectlyAndUpdateReceivedTotal() {
        CaseRecord row = caseRecord();
        AtomicReference<CaseFinanceTransaction> savedReceipt = new AtomicReference<>();
        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectOne(any())).thenReturn(null);
        when(transactions.selectList(any())).thenAnswer(invocation -> savedReceipt.get() == null
                ? List.of() : List.of(savedReceipt.get()));
        when(transactions.insert(any())).thenAnswer(invocation -> {
            savedReceipt.set(invocation.getArgument(0));
            return 1;
        });
        when(intakeFees.selectOne(any())).thenReturn(intakeFee());
        when(summaries.selectOne(any())).thenReturn(summary());
        when(invoices.selectList(any())).thenReturn(List.of());
        when(allocations.selectList(any())).thenReturn(List.of());
        when(invoiceService.list(CASE_ID, finance)).thenReturn(List.of());
        when(records.update(isNull(), any())).thenReturn(1);
        var request = new CaseFinanceRequest.SubmitTransaction(CASE_ID, 4L, CaseFinanceRules.RECEIPT,
                new BigDecimal("50.00"), CaseFinanceRules.LAWYER_FEE, "付款方", null, null,
                null, null, null, null, null, null, null, null, null, "receipt-request", null);

        var result = service.submitTransaction(request, finance);

        assertEquals(CaseFinanceRules.CONFIRMED, savedReceipt.get().getTransactionStatus());
        assertEquals(CaseFinanceRules.APPROVED, savedReceipt.get().getApprovalStatus());
        assertEquals(CaseFinanceRules.SETTLEMENT_COMPLETED, savedReceipt.get().getSettlementStatus());
        assertEquals(CaseFinanceRules.INVOICE_UNISSUED, savedReceipt.get().getInvoiceStatus());
        assertNull(savedReceipt.get().getInvoiceId());
        assertNotNull(savedReceipt.get().getOccurredAt());
        assertEquals(new BigDecimal("50.00"), result.getSummary().getCumulativeReceived());
        assertTrue(result.getPendingTransactions().isEmpty());
        verify(notifications, never()).send(any(), any(), any());
    }

    @Test
    void shouldRequireInvoiceForIssuedReceipt() {
        when(access.require(CASE_ID, finance, true, null)).thenReturn(caseRecord());
        allowFinanceSubmission(finance);

        var exception = assertThrows(IllegalArgumentException.class, () -> service.submitTransaction(
                receiptRequest("10.00", CaseFinanceRules.INVOICE_ISSUED, null), finance));

        assertEquals("已开票时请选择关联发票", exception.getMessage());
        verify(transactions, never()).insert(any(CaseFinanceTransaction.class));
        verifyNoInteractions(invoices);
    }

    @Test
    void shouldCountPendingApprovedAndLegacyReceiptsAgainstInvoiceCapacity() {
        when(access.require(CASE_ID, finance, true, null)).thenReturn(caseRecord());
        allowFinanceSubmission(finance);
        when(invoices.selectOne(any())).thenReturn(issuedInvoice("invoice-a", "100.00"));
        when(transactions.selectList(any())).thenReturn(List.of(
                transaction(CaseFinanceRules.RECEIPT, "10.00", CaseFinanceRules.PENDING,
                        CaseFinanceRules.SETTLEMENT_PENDING),
                transaction(CaseFinanceRules.RECEIPT, "10.00", CaseFinanceRules.APPROVED,
                        CaseFinanceRules.SETTLEMENT_COMPLETED),
                receipt(CaseFinanceRules.PENDING, "10.00"),
                receipt(CaseFinanceRules.CONFIRMED, "10.00")));

        var exception = assertThrows(IllegalArgumentException.class, () -> service.submitTransaction(
                receiptRequest("60.01", CaseFinanceRules.INVOICE_ISSUED, "invoice-a"), finance));

        assertEquals("收款金额不能超过关联发票的剩余可关联金额", exception.getMessage());
        verify(transactions, never()).insert(any(CaseFinanceTransaction.class));
    }

    @Test
    void shouldRejectReceiptWhenInvoiceCapacityIsFullyAllocated() {
        when(access.require(CASE_ID, finance, true, null)).thenReturn(caseRecord());
        allowFinanceSubmission(finance);
        when(invoices.selectOne(any())).thenReturn(issuedInvoice("invoice-a", "100.00"));
        when(transactions.selectList(any())).thenReturn(List.of(
                receipt(CaseFinanceRules.CONFIRMED, "100.00")));

        var exception = assertThrows(IllegalArgumentException.class, () -> service.submitTransaction(
                receiptRequest("0.01", CaseFinanceRules.INVOICE_ISSUED, "invoice-a"), finance));

        assertEquals("收款金额不能超过关联发票的剩余可关联金额", exception.getMessage());
        verify(transactions, never()).insert(any(CaseFinanceTransaction.class));
    }

    @Test
    void shouldAcceptExactInvoiceCapacityAndIgnoreRejectedOrCanceledReceipts() {
        CaseRecord row = caseRecord();
        CaseFinanceTransaction pending = receipt(CaseFinanceRules.PENDING, "40.00");
        CaseFinanceTransaction rejected = transaction(CaseFinanceRules.RECEIPT, "999.00",
                CaseFinanceRules.REJECTED, CaseFinanceRules.SETTLEMENT_CANCELED);
        CaseFinanceTransaction canceled = transaction(CaseFinanceRules.RECEIPT, "999.00",
                CaseFinanceRules.APPROVED, CaseFinanceRules.SETTLEMENT_CANCELED);
        AtomicReference<CaseFinanceTransaction> savedReceipt = new AtomicReference<>();
        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        allowFinanceSubmission(finance);
        when(transactions.selectList(any())).thenAnswer(invocation -> {
            var rows = new java.util.ArrayList<>(List.of(pending, rejected, canceled));
            if (savedReceipt.get() != null) rows.add(savedReceipt.get());
            return rows;
        });
        when(transactions.insert(any())).thenAnswer(invocation -> {
            savedReceipt.set(invocation.getArgument(0));
            return 1;
        });
        when(invoices.selectOne(any())).thenReturn(issuedInvoice("invoice-a", "100.00"));
        when(intakeFees.selectOne(any())).thenReturn(intakeFee());
        when(summaries.selectOne(any())).thenReturn(summary());
        when(records.update(isNull(), any())).thenReturn(1);

        service.submitTransaction(receiptRequest("60.00", null, "invoice-a"), finance);

        assertEquals(CaseFinanceRules.INVOICE_ISSUED, savedReceipt.get().getInvoiceStatus());
        assertEquals("invoice-a", savedReceipt.get().getInvoiceId());
        assertEquals(new BigDecimal("60.00"), savedReceipt.get().getAmount());
        verify(transactions).insert(savedReceipt.get());
    }

    @Test
    void shouldCountCompletedRefundAgainstAvailableRefundBalance() {
        CaseRecord row = caseRecord();
        var completedReceipt = transaction(CaseFinanceRules.RECEIPT, "100.00", CaseFinanceRules.APPROVED,
                CaseFinanceRules.SETTLEMENT_COMPLETED);
        var completedRefund = transaction(CaseFinanceRules.REFUND, "60.00", CaseFinanceRules.APPROVED,
                CaseFinanceRules.SETTLEMENT_COMPLETED);
        when(access.require(CASE_ID, handler, true, null)).thenReturn(row);
        allowFinanceSubmission(handler);
        when(transactions.selectList(any())).thenReturn(List.of(completedReceipt, completedRefund));
        var request = transactionRequest(CaseFinanceRules.REFUND, "40.01", null);

        var exception = assertThrows(IllegalArgumentException.class, () -> service.submitTransaction(request, handler));

        assertEquals("退款金额不能超过案件当前可退金额", exception.getMessage());
        verify(transactions, never()).insert(any(CaseFinanceTransaction.class));
    }

    @Test
    void shouldRejectInvoiceRefundAboveLinkedInvoiceNetReceipts() {
        CaseRecord row = caseRecord();
        var linkedReceipt = transaction(CaseFinanceRules.RECEIPT, "50.00", CaseFinanceRules.APPROVED,
                CaseFinanceRules.SETTLEMENT_COMPLETED);
        linkedReceipt.setInvoiceId("invoice-a");
        var unlinkedReceipt = transaction(CaseFinanceRules.RECEIPT, "50.00", CaseFinanceRules.APPROVED,
                CaseFinanceRules.SETTLEMENT_COMPLETED);
        var linkedRefund = transaction(CaseFinanceRules.REFUND, "10.00", CaseFinanceRules.APPROVED,
                CaseFinanceRules.SETTLEMENT_COMPLETED);
        linkedRefund.setInvoiceId("invoice-a");
        when(access.require(CASE_ID, handler, true, null)).thenReturn(row);
        allowFinanceSubmission(handler);
        when(transactions.selectList(any())).thenReturn(
                List.of(linkedReceipt, unlinkedReceipt, linkedRefund), List.of(linkedReceipt, linkedRefund));
        CaseInvoice invoice = new CaseInvoice();
        invoice.setId("invoice-a");
        invoice.setInvoiceStatus("issued");
        invoice.setInvoiceAmount(new BigDecimal("50.00"));
        when(invoices.selectOne(any())).thenReturn(invoice);
        var request = transactionRequest(CaseFinanceRules.REFUND, "40.01", "invoice-a");

        var exception = assertThrows(IllegalArgumentException.class, () -> service.submitTransaction(request, handler));

        assertEquals("退款金额不能超过该发票当前可退金额", exception.getMessage());
        verify(transactions, never()).insert(any(CaseFinanceTransaction.class));
    }

    @Test
    void shouldRejectReservePaymentAbovePartialVoidAdjustedPayable() {
        CaseRecord row = caseRecord();
        CaseInvoiceAllocation allocation = new CaseInvoiceAllocation();
        allocation.setId("allocation-a");
        allocation.setInvoiceId("invoice-a");
        allocation.setReservePayable(new BigDecimal("100.00"));
        allocation.setReservePaid(BigDecimal.ZERO.setScale(2));
        CaseInvoice invoice = new CaseInvoice();
        invoice.setId("invoice-a");
        invoice.setInvoiceAmount(new BigDecimal("1000.00"));
        var partialVoid = transaction(CaseFinanceRules.INVOICE_VOID, "0.00", CaseFinanceRules.APPROVED,
                CaseFinanceRules.SETTLEMENT_COMPLETED);
        partialVoid.setInvoiceId("invoice-a");
        partialVoid.setVoidAmount(new BigDecimal("500.00"));
        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(allocations.selectOne(any())).thenReturn(allocation);
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(transactions.selectList(any())).thenReturn(List.of(partialVoid));
        var request = new CaseFinanceRequest.CompleteReservePayment(CASE_ID, 4L, "allocation-a",
                new BigDecimal("50.01"), java.time.LocalDateTime.now(), null);

        var exception = assertThrows(IllegalArgumentException.class, () -> service.completeReservePayment(request, finance));

        assertEquals("支付金额不能超过该分配主体的未付预留款", exception.getMessage());
        verify(allocations, never()).updateById(any(CaseInvoiceAllocation.class));
        verify(transactions, never()).insert(any(CaseFinanceTransaction.class));
    }

    @Test
    void shouldRejectRegularAllocationPaymentAboveItsUnpaidBalance() {
        CaseRecord row = caseRecord();
        CaseInvoiceAllocation allocation = new CaseInvoiceAllocation();
        allocation.setId("allocation-a");
        allocation.setInvoiceId("invoice-a");
        allocation.setPayableTotal(new BigDecimal("100.00"));
        allocation.setReservePayable(new BigDecimal("20.00"));
        allocation.setReservePaid(new BigDecimal("10.00"));
        CaseInvoice invoice = issuedInvoice("invoice-a", "100.00");
        CaseFinanceTransaction priorRegularPayment = transaction(CaseFinanceRules.ALLOCATION_PAYMENT, "65.00",
                CaseFinanceRules.APPROVED, CaseFinanceRules.SETTLEMENT_COMPLETED);
        priorRegularPayment.setAllocationId("allocation-a");

        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(allocations.selectOne(any())).thenReturn(allocation);
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(transactions.selectList(any())).thenReturn(List.of(), List.of(priorRegularPayment));
        var request = new CaseFinanceRequest.CompleteReservePayment(CASE_ID, 4L, "allocation-a",
                new BigDecimal("15.01"), java.time.LocalDateTime.now(), null, false, null);

        var exception = assertThrows(IllegalArgumentException.class,
                () -> service.completeReservePayment(request, finance));

        assertEquals("支付金额不能超过该分配主体的未付普通款", exception.getMessage());
        verify(allocations, never()).updateById(any(CaseInvoiceAllocation.class));
        verify(transactions, never()).insert(any(CaseFinanceTransaction.class));
    }

    @Test
    void shouldKeepPaidReserveForFullyVoidedInvoice() {
        CaseRecord row = caseRecord();
        CaseInvoiceAllocation allocation = new CaseInvoiceAllocation();
        allocation.setId("allocation-a");
        allocation.setInvoiceId("invoice-a");
        allocation.setReservePayable(new BigDecimal("100.00"));
        allocation.setReservePaid(new BigDecimal("25.00"));
        when(access.require(CASE_ID, finance, false, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(allocations.selectList(any())).thenReturn(List.of(allocation));
        when(invoices.selectList(any())).thenReturn(List.of());
        when(summaries.selectOne(any())).thenReturn(null);
        when(intakeFees.selectOne(any())).thenReturn(intakeFee());
        when(transactions.selectList(any())).thenReturn(List.of());
        when(invoiceService.list(CASE_ID, finance)).thenReturn(List.of());

        var result = service.detail(CASE_ID, finance);

        assertEquals(new BigDecimal("25.00"), result.getSummary().getPaidReserve());
        assertEquals(BigDecimal.ZERO, result.getSummary().getPayableReserve());
    }

    @Test
    void shouldExposeAllocatedReceiptAmountIncludingPendingReceiptsBeforeRefunds() {
        when(access.require(CASE_ID, finance, false, null)).thenReturn(caseRecord());
        allowFinanceSubmission(finance);
        var invoice = new CaseInvoiceVO();
        invoice.setId("invoice-a");
        var unused = new CaseInvoiceVO();
        unused.setId("invoice-b");
        when(invoiceService.list(CASE_ID, finance)).thenReturn(List.of(invoice, unused));
        var linked = List.of(receipt(CaseFinanceRules.CONFIRMED, "70.00"), receipt(CaseFinanceRules.PENDING, "30.00"),
                receipt(CaseFinanceRules.REJECTED, "20.00"),
                transaction(CaseFinanceRules.REFUND, "10.00", CaseFinanceRules.APPROVED, CaseFinanceRules.COMPLETED),
                transaction(CaseFinanceRules.RECEIPT, "15.00", CaseFinanceRules.APPROVED, CaseFinanceRules.SETTLEMENT_CANCELED));
        linked.forEach(item -> item.setInvoiceId(invoice.getId()));
        when(transactions.selectList(any())).thenReturn(linked);

        var detail = service.detail(CASE_ID, finance);

        assertEquals(new BigDecimal("100.00"), detail.getInvoices().get(0).getAllocatedReceiptAmount());
        assertEquals(0, BigDecimal.ZERO.compareTo(detail.getInvoices().get(1).getAllocatedReceiptAmount()));
    }

    @Test
    void shouldLimitFinanceDetailForCaseCollaborators() {
        when(access.require(CASE_ID, handler, false, null)).thenReturn(caseRecord());
        when(members.selectCount(any())).thenReturn(0L, 1L);
        doNothing().when(access).requireHandler(any(CaseRecord.class), eq(handler));
        when(invoiceService.list(CASE_ID, handler)).thenReturn(List.of());

        var result = service.detail(CASE_ID, handler);

        assertTrue(result.isLimitedFinanceView());
        assertFalse(result.isCanViewFinancialTotals());
        assertNull(result.getSummary().getCumulativeReceivable());
        assertNull(result.getSummary().getCumulativeInvoiced());
        assertFalse(result.isCanSubmitReceipt());
        assertFalse(result.isCanSubmitAdjustment());
        assertFalse(result.isCanSubmitTransaction());
        verify(transactions, never()).selectList(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"co-user", "assistant-user", "sales-user"})
    void shouldKeepInvoicesAndOnlyCurrentAllocationInLimitedFinanceDetails(String userId) {
        RequestContext viewer = RequestContext.builder()
                .tenantId(TENANT_ID).userId(userId).username(userId).build();
        CaseInvoiceVO invoice = new CaseInvoiceVO();
        invoice.setId("invoice-a");
        CaseInvoiceAllocationVO allocation = new CaseInvoiceAllocationVO();
        allocation.setSubjectId(userId);
        allocation.setAllocationRatio(new BigDecimal("50.0000"));
        invoice.setAllocations(List.of(allocation));
        when(access.require(CASE_ID, viewer, false, null)).thenReturn(caseRecord());
        when(members.selectCount(any())).thenReturn(0L);
        when(invoiceService.list(CASE_ID, viewer)).thenReturn(List.of(invoice));

        var result = service.detail(CASE_ID, viewer);

        assertTrue(result.isLimitedFinanceView());
        assertFalse(result.isCanViewFinancialTotals());
        assertNull(result.getSummary().getCumulativeReceivable());
        assertNull(result.getSummary().getCumulativeInvoiced());
        assertNull(result.getSummary().getCumulativeReceived());
        assertTrue(result.getTransactions().isEmpty());
        assertTrue(result.getPendingTransactions().isEmpty());
        assertEquals(1, result.getInvoices().size());
        assertNull(result.getInvoices().get(0).getAllocatedReceiptAmount());
        assertEquals(List.of(userId), result.getInvoices().get(0).getAllocations().stream()
                .map(CaseInvoiceAllocationVO::getSubjectId).toList());
        verify(transactions, never()).selectList(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {CaseFinanceRules.RECEIPT, CaseFinanceRules.REFUND,
            CaseFinanceRules.INVOICE_VOID, CaseFinanceRules.INVOICE_REFUND})
    void leadLawyerCannotCreateFinanceTransactions(String type) {
        CaseRecord row = caseRecord();
        row.setCaseStatus(CaseRules.CONTRACT_EFFECTIVE);
        var invoice = issuedInvoice("invoice-a", "200.00");
        var previousReceipt = receipt(CaseFinanceRules.CONFIRMED, "50.00");
        previousReceipt.setInvoiceId(invoice.getId());
        when(access.require(CASE_ID, handler, true, null)).thenReturn(row);
        when(members.selectCount(any())).thenReturn(1L);
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(intakeFees.selectOne(any())).thenReturn(intakeFee());
        when(records.update(isNull(), any())).thenReturn(1);
        when(transactions.selectList(any())).thenReturn(List.of(previousReceipt));
        when(transactions.insert(any(CaseFinanceTransaction.class))).thenAnswer(invocation -> {
            CaseFinanceTransaction saved = invocation.getArgument(0);
            when(transactions.selectList(any())).thenReturn(List.of(previousReceipt, saved));
            return 1;
        });

        var exception = assertThrows(IllegalArgumentException.class,
                () -> service.submitTransaction(transactionRequest(type, "10.00", invoice.getId()), handler));

        assertEquals("仅当前租户财务主管可新增案件收支明细", exception.getMessage());
        verify(transactions, never()).insert(any(CaseFinanceTransaction.class));
    }

    @Test
    void financeManagerCanSubmitInvoiceVoidWithoutCaseEditRole() {
        CaseRecord row = caseRecord();
        CaseInvoice invoice = issuedInvoice("invoice-a", "500.00");
        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectOne(any())).thenReturn(null);
        when(transactions.selectList(any())).thenReturn(List.of());
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(invoices.selectList(any())).thenReturn(List.of());
        when(allocations.selectList(any())).thenReturn(List.of());
        when(summaries.selectOne(any())).thenReturn(summary());
        when(invoiceService.list(CASE_ID, finance)).thenReturn(List.of());
        when(records.update(isNull(), any())).thenReturn(1);
        var request = new CaseFinanceRequest.SubmitTransaction(CASE_ID, 4L, CaseFinanceRules.INVOICE_VOID,
                BigDecimal.ZERO, null, null, null, null, java.time.LocalDateTime.now(), null, null,
                invoice.getId(), new BigDecimal("100.00"), null, null, "approval-a", "退票原因", "request-void", null);

        service.submitTransaction(request, finance);

        verify(transactions).insert(argThat(saved -> CaseFinanceRules.INVOICE_VOID.equals(saved.getTransactionType())
                && finance.getUserId().equals(saved.getApplicantUserId())));
        verify(notifications, never()).send(any(), any(), any());
        verify(transactions).insert(argThat(saved -> CaseFinanceRules.CONFIRMED.equals(saved.getTransactionStatus())
                && CaseFinanceRules.APPROVED.equals(saved.getApprovalStatus())
                && CaseFinanceRules.SETTLEMENT_COMPLETED.equals(saved.getSettlementStatus())
                && finance.getUserId().equals(saved.getConfirmedBy())));
    }

    @Test
    void nonFinanceManagerCannotDeleteFinanceTransaction() {
        var request = new CaseFinanceRequest.DeleteTransaction(CASE_ID, 4L, RECEIPT_ID);

        assertThrows(IllegalArgumentException.class, () -> service.deleteTransaction(request, handler));

        verifyNoInteractions(access, transactions, notifications);
    }

    @ParameterizedTest
    @CsvSource({
            "receipt,issued,invoice-a",
            "receipt,issued,",
            "receipt,,invoice-a",
            "receipt,'',invoice-a",
            "receipt,'   ',invoice-a",
            "refund,issued,invoice-a",
            "invoice_void,issued,invoice-a",
            "invoice_refund,issued,invoice-a"
    })
    void financeManagerCannotEditOrDeleteInvoicedTransaction(String type, String invoiceStatus, String invoiceId) {
        CaseFinanceTransaction invoiced = transaction(type, "100.00", CaseFinanceRules.APPROVED,
                CaseFinanceRules.SETTLEMENT_COMPLETED);
        invoiced.setInvoiceStatus(invoiceStatus);
        invoiced.setInvoiceId(invoiceId);
        when(access.require(CASE_ID, finance, true, null)).thenReturn(caseRecord());
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectOne(any())).thenReturn(invoiced);
        var update = new CaseFinanceRequest.UpdateTransaction(CASE_ID, 4L, RECEIPT_ID, BigDecimal.ONE,
                CaseFinanceRules.LAWYER_FEE, "更正付款方", null, null, java.time.LocalDateTime.now(),
                "bank_transfer", CaseFinanceRules.INVOICE_UNISSUED, null, null, 0, null, null, null, null);

        var editError = assertThrows(IllegalArgumentException.class, () -> service.updateTransaction(update, finance));
        var deleteError = assertThrows(IllegalArgumentException.class, () -> service.deleteTransaction(
                new CaseFinanceRequest.DeleteTransaction(CASE_ID, 4L, RECEIPT_ID), finance));

        assertEquals("已开票的收支明细不可编辑或删除", editError.getMessage());
        assertEquals(editError.getMessage(), deleteError.getMessage());
        assertEquals(new BigDecimal("100.00"), invoiced.getAmount());
        assertEquals(invoiceStatus, invoiced.getInvoiceStatus());
        assertEquals(invoiceId, invoiced.getInvoiceId());
        verify(transactions, never()).updateById(any(CaseFinanceTransaction.class));
        verify(transactions, never()).update(isNull(), any());
        verifyNoInteractions(notifications, invoices, summaries, actions, records);
    }

    @ParameterizedTest
    @CsvSource({
            "issued,invoice-a,issued,false",
            "issued,,issued,false",
            ",invoice-a,issued,false",
            "'   ',invoice-a,issued,false",
            "unissued,,unissued,true",
            "unissued,invoice-a,unissued,true",
            ",,unissued,true"
    })
    void shouldExposeReceiptModificationCapabilitiesForInvoiceStatus(String invoiceStatus, String invoiceId,
                                                                      String expectedStatus, boolean canModify) {
        CaseFinanceTransaction transaction = transaction(CaseFinanceRules.RECEIPT, "100.00",
                CaseFinanceRules.APPROVED, CaseFinanceRules.SETTLEMENT_COMPLETED);
        transaction.setInvoiceStatus(invoiceStatus);
        transaction.setInvoiceId(invoiceId);
        when(access.require(CASE_ID, finance, false, null)).thenReturn(caseRecord());
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectList(any())).thenReturn(List.of(transaction));

        var detail = service.detail(CASE_ID, finance);
        var result = detail.getTransactions().get(0);

        assertEquals(expectedStatus, result.getInvoiceStatus());
        assertEquals(canModify, result.isCanEdit());
        assertEquals(canModify, result.isCanDelete());
    }

    @Test
    void financeManagerCanEditUnissuedReceipt() {
        CaseFinanceTransaction receipt = transaction(CaseFinanceRules.RECEIPT, "50.00",
                CaseFinanceRules.APPROVED, CaseFinanceRules.SETTLEMENT_COMPLETED);
        receipt.setInvoiceStatus(CaseFinanceRules.INVOICE_UNISSUED);
        when(access.require(CASE_ID, finance, true, null)).thenReturn(caseRecord());
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectOne(any())).thenReturn(receipt);
        when(transactions.selectList(any())).thenReturn(List.of(receipt));
        when(intakeFees.selectOne(any())).thenReturn(intakeFee());
        when(summaries.selectOne(any())).thenReturn(summary());
        when(records.update(isNull(), any())).thenReturn(1);
        var request = new CaseFinanceRequest.UpdateTransaction(CASE_ID, 4L, RECEIPT_ID, new BigDecimal("60.00"),
                CaseFinanceRules.LAWYER_FEE, "更正付款方", null, null, java.time.LocalDateTime.now(),
                "bank_transfer", CaseFinanceRules.INVOICE_UNISSUED, null, null, 0, null, null, null, null);

        var result = service.updateTransaction(request, finance);

        assertEquals(new BigDecimal("60.00"), receipt.getAmount());
        assertEquals(CaseFinanceRules.INVOICE_UNISSUED, receipt.getInvoiceStatus());
        assertTrue(result.getTransactions().get(0).isCanEdit());
        assertTrue(result.getTransactions().get(0).isCanDelete());
        verify(transactions).updateById(receipt);
        assertEquals(5L, result.getRevision());
    }

    @Test
    void financeManagerCanDeleteTransactionAndRefreshSummary() {
        CaseRecord row = caseRecord();
        CaseFinanceTransaction transaction = transaction(CaseFinanceRules.RECEIPT, "100.00",
                CaseFinanceRules.APPROVED, CaseFinanceRules.SETTLEMENT_COMPLETED);
        transaction.setInvoiceId(null);
        transaction.setInvoiceStatus(CaseFinanceRules.INVOICE_UNISSUED);
        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectOne(any())).thenReturn(transaction);
        when(transactions.selectList(any())).thenReturn(List.of());
        when(invoices.selectList(any())).thenReturn(List.of());
        when(allocations.selectList(any())).thenReturn(List.of());
        when(intakeFees.selectOne(any())).thenReturn(intakeFee());
        when(summaries.selectOne(any())).thenReturn(summary());
        when(invoiceService.list(CASE_ID, finance)).thenReturn(List.of());
        when(records.update(isNull(), any())).thenReturn(1);

        var result = service.deleteTransaction(new CaseFinanceRequest.DeleteTransaction(CASE_ID, 4L, RECEIPT_ID), finance);

        assertEquals(1, transaction.getDeleteFlag());
        verify(transactions).updateById(transaction);
        verify(notifications).complete(transaction, finance);
        assertEquals(5L, result.getRevision());
        var action = org.mockito.ArgumentCaptor.forClass(com.lawoffice.casefile.entity.CaseBusinessAction.class);
        verify(actions).insert(action.capture());
        assertEquals("deleted", action.getValue().getActionStatus());
        assertTrue(action.getValue().getRemark().contains("收费"));
    }

    @Test
    void financeManagerCanEditRejectedAndApprovedVoidTransactions() {
        CaseRecord row = caseRecord();
        CaseInvoice invoice = issuedInvoice("invoice-a", "500.00");
        CaseFinanceTransaction rejected = receipt(CaseFinanceRules.REJECTED, "0.00");
        rejected.setTransactionType(CaseFinanceRules.INVOICE_VOID);
        rejected.setApprovalStatus(CaseFinanceRules.REJECTED);
        rejected.setSettlementStatus(CaseFinanceRules.SETTLEMENT_CANCELED);
        rejected.setInvoiceId(invoice.getId());
        rejected.setIdempotencyKey("request-void");
        when(access.require(CASE_ID, finance, true, null)).thenReturn(row);
        when(roles.isFinanceManager(finance)).thenReturn(true);
        when(transactions.selectOne(any())).thenReturn(rejected);
        when(transactions.selectList(any())).thenReturn(List.of(rejected));
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(invoices.selectList(any())).thenReturn(List.of());
        when(allocations.selectList(any())).thenReturn(List.of());
        when(summaries.selectOne(any())).thenReturn(summary());
        when(invoiceService.list(CASE_ID, finance)).thenReturn(List.of());
        when(records.update(isNull(), any())).thenReturn(1);
        var request = new CaseFinanceRequest.UpdateTransaction(CASE_ID, 4L, RECEIPT_ID, BigDecimal.ZERO,
                null, null, null, null, java.time.LocalDateTime.now(), null, null, invoice.getId(),
                new BigDecimal("400.00"), null, null, "approval-a", "修改后的退票原因", "修改后备注");

        var updatedDetail = service.updateTransaction(request, finance);

        assertEquals(CaseFinanceRules.APPROVED, rejected.getApprovalStatus());
        assertEquals(CaseFinanceRules.CONFIRMED, rejected.getTransactionStatus());
        assertEquals(CaseFinanceRules.SETTLEMENT_COMPLETED, rejected.getSettlementStatus());
        assertNull(rejected.getReviewerUserId());
        assertNull(rejected.getReviewComment());
        assertEquals(finance.getUserId(), rejected.getConfirmedBy());
        assertNotNull(rejected.getConfirmedAt());
        var updatedTransaction = updatedDetail.getTransactions().stream()
                .filter(item -> RECEIPT_ID.equals(item.getId())).findFirst().orElseThrow();
        assertTrue(updatedTransaction.isCanEdit());
        assertFalse(updatedTransaction.isCanReview());
        assertTrue(updatedDetail.isCanSubmitReceipt());
        assertTrue(updatedDetail.isCanSubmitAdjustment());
        assertTrue(updatedDetail.isCanSubmitTransaction());
        verify(transactions).updateById(rejected);
        verify(notifications, never()).send(any(), any(), any());
        var editAction = org.mockito.ArgumentCaptor.forClass(com.lawoffice.casefile.entity.CaseBusinessAction.class);
        verify(actions).insert(editAction.capture());
        assertEquals("updated", editAction.getValue().getActionStatus());
        assertTrue(editAction.getValue().getRemark().contains("退票金额"));

        rejected.setApprovalStatus(CaseFinanceRules.APPROVED);
        rejected.setSettlementStatus(CaseFinanceRules.SETTLEMENT_COMPLETED);
        when(transactions.selectOne(any())).thenReturn(rejected);

        var approvedRequest = new CaseFinanceRequest.UpdateTransaction(CASE_ID, 5L, RECEIPT_ID, BigDecimal.ZERO,
                null, null, null, null, java.time.LocalDateTime.now(), null, null, invoice.getId(),
                new BigDecimal("400.00"), null, null, "approval-a", "修改后的退票原因", "修改后备注");
        service.updateTransaction(approvedRequest, finance);
        assertEquals(CaseFinanceRules.APPROVED, rejected.getApprovalStatus());
    }


    private static CaseRecord caseRecord() {
        CaseRecord row = new CaseRecord();
        row.setId(CASE_ID);
        row.setTenantId(TENANT_ID);
        row.setCaseStatus(CaseRules.CLOSING);
        row.setRevision(4L);
        return row;
    }

    private static CaseIntakeFee intakeFee() {
        CaseIntakeFee fee = new CaseIntakeFee();
        fee.setCumulativeReceivable(new BigDecimal("100.00"));
        return fee;
    }

    private static CaseFinanceSummary summary() {
        CaseFinanceSummary summary = new CaseFinanceSummary();
        summary.setId("summary-a");
        summary.setTenantId(TENANT_ID);
        summary.setCaseId(CASE_ID);
        summary.setCumulativeReceivable(new BigDecimal("500.00"));
        summary.setCumulativeInvoiced(new BigDecimal("500.00"));
        summary.setCumulativeReceived(BigDecimal.ZERO);
        summary.setCumulativeRefunded(BigDecimal.ZERO);
        summary.setActualReceived(BigDecimal.ZERO);
        summary.setPayableReserve(BigDecimal.ZERO);
        summary.setPaidReserve(BigDecimal.ZERO);
        return summary;
    }

    private static CaseInvoice issuedInvoice(String id, String amount) {
        CaseInvoice invoice = new CaseInvoice();
        invoice.setId(id);
        invoice.setTenantId(TENANT_ID);
        invoice.setCaseId(CASE_ID);
        invoice.setInvoiceStatus("issued");
        invoice.setInvoiceAmount(new BigDecimal(amount));
        return invoice;
    }

    private static CaseFinanceTransaction receipt(String status, String amount) {
        CaseFinanceTransaction row = new CaseFinanceTransaction();
        row.setId(RECEIPT_ID);
        row.setTenantId(TENANT_ID);
        row.setCaseId(CASE_ID);
        row.setTransactionType(CaseFinanceRules.RECEIPT);
        row.setTransactionStatus(status);
        row.setAmount(new BigDecimal(amount));
        return row;
    }

    private void allowFinanceSubmission(RequestContext context) {
        when(roles.isFinanceManager(context)).thenReturn(true);
        Permission edit = new Permission();
        edit.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of(edit));
    }

    private CaseFinanceRequest.SubmitTransaction transactionRequest(String type, String amount, String invoiceId) {
        return new CaseFinanceRequest.SubmitTransaction(CASE_ID, 4L, type, new BigDecimal(amount),
                null, "付款方", "1234567890", "开户行", null, null, null, invoiceId,
                null, null, null, null, "测试退款原因", "request-" + type, null);
    }

    private CaseFinanceRequest.SubmitTransaction receiptRequest(String amount, String invoiceStatus, String invoiceId) {
        return new CaseFinanceRequest.SubmitTransaction(CASE_ID, 4L, CaseFinanceRules.RECEIPT,
                new BigDecimal(amount), CaseFinanceRules.LAWYER_FEE, "付款方", null, null,
                null, null, invoiceStatus, invoiceId, null, null, null, null, null, "receipt-request", null);
    }

    private static CaseFinanceTransaction transaction(String type, String amount, String approvalStatus,
                                                       String settlementStatus) {
        CaseFinanceTransaction row = receipt(approvalStatus, amount);
        row.setTransactionType(type);
        row.setApprovalStatus(approvalStatus);
        row.setSettlementStatus(settlementStatus);
        return row;
    }
}
