package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.constant.CaseFinanceRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseBusinessAction;
import com.lawoffice.casefile.entity.CaseFinanceSummary;
import com.lawoffice.casefile.entity.CaseFinanceTransaction;
import com.lawoffice.casefile.entity.CaseIntakeClient;
import com.lawoffice.casefile.entity.CaseIntakeFee;
import com.lawoffice.casefile.entity.CaseInvoice;
import com.lawoffice.casefile.entity.CaseInvoiceAllocation;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseUserRelation;
import com.lawoffice.casefile.mapper.CaseBusinessActionMapper;
import com.lawoffice.casefile.mapper.CaseFinanceSummaryMapper;
import com.lawoffice.casefile.mapper.CaseFinanceTransactionMapper;
import com.lawoffice.casefile.mapper.CaseIntakeClientMapper;
import com.lawoffice.casefile.mapper.CaseIntakeFeeMapper;
import com.lawoffice.casefile.mapper.CaseInvoiceMapper;
import com.lawoffice.casefile.mapper.CaseInvoiceAllocationMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.mapper.CaseUserRelationMapper;
import com.lawoffice.casefile.req.CaseFinanceRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseFinanceNotificationService;
import com.lawoffice.casefile.service.ICaseFinanceService;
import com.lawoffice.casefile.service.ICaseInvoiceService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.vo.CaseFinanceDetailVO;
import com.lawoffice.casefile.vo.CaseFinanceSummaryVO;
import com.lawoffice.casefile.vo.CaseFinanceTransactionVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.util.EntityFillUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.LinkedHashMap;

/** 收款申请、财务主管确认和案件财务汇总的事务边界。 */
@Service
@RequiredArgsConstructor
public class CaseFinanceServiceImpl implements ICaseFinanceService {
    private final ICaseAccessService access;
    private final ICaseReviewAccessService reviewAccess;
    private final IUserService users;
    private final ICaseInvoiceService invoiceService;
    private final ICaseFinanceNotificationService notifications;
    private final CaseFinanceTransactionMapper transactions;
    private final CaseFinanceSummaryMapper summaries;
    private final CaseIntakeFeeMapper intakeFees;
    private final CaseIntakeClientMapper intakeClients;
    private final CaseInvoiceMapper invoices;
    private final CaseInvoiceAllocationMapper invoiceAllocations;
    private final CaseBusinessActionMapper actions;
    private final CaseRecordMapper records;
    private final CaseUserRelationMapper members;

    @Override
    @Transactional(readOnly = true)
    public CaseFinanceDetailVO detail(String caseId, RequestContext context) {
        CaseRecord row = access.require(caseId, context, false, null);
        return buildDetail(row, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseFinanceDetailVO submitTransaction(CaseFinanceRequest.SubmitTransaction request, RequestContext context) {
        CaseRecord row = access.require(request.caseId(), context, true, null);
        String type = request.transactionType().trim();
        if (!CaseFinanceRules.ALL_SUBMIT_TYPES.contains(type)) {
            throw new IllegalArgumentException("请选择有效的收支类型");
        }
        requireCanSubmit(row, context, type);
        String invoiceStatus = resolveInvoiceStatus(type, request.invoiceStatus(), request.invoiceId());
        String invoiceId = resolveInvoiceId(type, invoiceStatus, request.invoiceId());
        String key = request.idempotencyKey().trim();
        CaseFinanceTransaction previous = findByIdempotency(row, key);
        if (previous != null) {
            if (!Objects.equals(previous.getApplicantUserId(), context.getUserId())
                    || !Objects.equals(previous.getTransactionType(), type)
                    || previous.getAmount().compareTo(request.amount()) != 0
                    || !Objects.equals(previous.getVoidAmount(), request.voidAmount())
                    || !Objects.equals(blankToNull(previous.getCounterpartyName()), blankToNull(request.counterpartyName()))
                    || !Objects.equals(blankToNull(previous.getApprovalReference()), blankToNull(request.approvalReference()))
                    || !Objects.equals(blankToNull(previous.getRefundReason()), blankToNull(request.refundReason()))
                    || !Objects.equals(resolveInvoiceStatus(type, previous.getInvoiceStatus(), previous.getInvoiceId()), invoiceStatus)
                    || !Objects.equals(resolveInvoiceId(type, previous.getInvoiceStatus(), previous.getInvoiceId()), invoiceId)
                    || !Objects.equals(blankToNull(previous.getRemark()), blankToNull(request.remark()))) {
                throw new IllegalArgumentException("该幂等键已用于其他财务申请");
            }
            return buildDetail(row, context);
        }
        requireRevision(row, request.revision());
        requireReceiptStatus(row);
        validateTransaction(request, row, context, type);
        if (CaseFinanceRules.RECEIPT.equals(type)) {
            requireAvailableAmount(row, request.amount());
        } else if (CaseFinanceRules.REFUND.equals(type) || CaseFinanceRules.INVOICE_REFUND.equals(type)) {
            requireAvailableRefund(row, request.amount());
            if (StringUtils.hasText(request.invoiceId())) {
                requireAvailableInvoiceRefund(row, request.invoiceId(), request.amount(), context);
            }
        }

        CaseFinanceTransaction transaction = new CaseFinanceTransaction();
        transaction.setId(IdWorker.getIdStr());
        transaction.setTenantId(context.getTenantId());
        transaction.setCaseId(row.getId());
        transaction.setTransactionType(type);
        transaction.setFeeType(blankToNull(request.feeType()));
        transaction.setCounterpartyName(StringUtils.hasText(request.counterpartyName())
                ? request.counterpartyName().trim() : CaseFinanceRules.RECEIPT.equals(type) ? resolveCounterparty(row, context) : null);
        transaction.setAccountNumberSnapshot(blankToNull(request.accountNumberSnapshot()));
        transaction.setBankName(blankToNull(request.bankName()));
        transaction.setAmount(request.amount());
        transaction.setOccurredAt(request.occurredAt());
        transaction.setPaymentMethod(blankToNull(request.paymentMethod()));
        transaction.setInvoiceStatus(invoiceStatus);
        transaction.setInvoiceId(invoiceId);
        transaction.setVoidAmount(resolveVoidAmount(request));
        transaction.setReserveFlag(request.reserveFlag() == null ? 0 : request.reserveFlag());
        transaction.setReserveAmount(request.reserveAmount());
        transaction.setApprovalReference(blankToNull(request.approvalReference()));
        transaction.setRefundReason(blankToNull(request.refundReason()));
        transaction.setApplicantUserId(context.getUserId());
        transaction.setApplicantName(reviewAccess.operatorName(context));
        transaction.setIdempotencyKey(key);
        transaction.setRemark(blankToNull(request.remark()));
        markDirectSave(transaction, context, request.occurredAt());
        EntityFillUtils.fillAuditFields(transaction, context, true);
        transactions.insert(transaction);

        syncInvoiceVoidStatus(row, transaction.getInvoiceId(), context);
        recalculateSummary(row, context);
        saveAction(row, transaction, context, "saved", request.remark());
        updateCaseRevision(row, context);
        return buildDetail(row, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseFinanceDetailVO updateTransaction(CaseFinanceRequest.UpdateTransaction request, RequestContext context) {
        if (!reviewAccess.isFinanceManager(context)) {
            throw new IllegalArgumentException("仅当前租户财务主管可编辑财务申请");
        }
        CaseRecord row = access.require(request.caseId(), context, true, null);
        requireRevision(row, request.revision());
        requireReceiptStatus(row);
        CaseFinanceTransaction transaction = transactions.selectOne(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getId, request.transactionId())
                .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .in(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.ALL_SUBMIT_TYPES)
                .eq(CaseFinanceTransaction::getDeleteFlag, 0)
                .last("FOR UPDATE"));
        if (transaction == null) throw new IllegalArgumentException("收支明细不存在");
        if (isInvoiced(transaction)) {
            throw new IllegalArgumentException("已开票的收支明细不可编辑或删除");
        }
        if (CaseFinanceRules.RESERVE_PAYMENT.equals(transaction.getTransactionType())) {
            throw new IllegalArgumentException("预留款支付明细不可直接修改");
        }

        String type = transaction.getTransactionType();
        String previousInvoiceId = transaction.getInvoiceId();
        String invoiceStatus = resolveInvoiceStatus(type, request.invoiceStatus(), request.invoiceId());
        String invoiceId = resolveInvoiceId(type, invoiceStatus, request.invoiceId());
        CaseFinanceRequest.SubmitTransaction values = new CaseFinanceRequest.SubmitTransaction(
                request.caseId(), request.revision(), type, request.amount(), request.feeType(),
                request.counterpartyName(), request.accountNumberSnapshot(), request.bankName(), request.occurredAt(),
                request.paymentMethod(), request.invoiceStatus(), request.invoiceId(), request.voidAmount(),
                request.reserveFlag(), request.reserveAmount(), request.approvalReference(), request.refundReason(),
                transaction.getIdempotencyKey(), request.remark());
        validateTransaction(values, row, context, type, transaction.getId());
        if (CaseFinanceRules.RECEIPT.equals(type)) {
            requireAvailableAmount(row, request.amount(), transaction.getId());
        }
        if (CaseFinanceRules.REFUND.equals(type) || CaseFinanceRules.INVOICE_REFUND.equals(type)) {
            requireAvailableRefund(row, request.amount(), transaction.getId());
            if (StringUtils.hasText(request.invoiceId())) {
                requireAvailableInvoiceRefund(row, request.invoiceId(), request.amount(), context, transaction.getId());
            }
        }

        boolean legacyPending = isPending(transaction);
        String changeDescription = describeChanges(transaction, request);
        transaction.setAmount(request.amount());
        transaction.setFeeType(blankToNull(request.feeType()));
        transaction.setCounterpartyName(blankToNull(request.counterpartyName()));
        transaction.setAccountNumberSnapshot(blankToNull(request.accountNumberSnapshot()));
        transaction.setBankName(blankToNull(request.bankName()));
        transaction.setOccurredAt(request.occurredAt());
        transaction.setPaymentMethod(blankToNull(request.paymentMethod()));
        transaction.setInvoiceStatus(invoiceStatus);
        transaction.setInvoiceId(invoiceId);
        transaction.setVoidAmount(resolveVoidAmount(values));
        transaction.setReserveFlag(request.reserveFlag() == null ? 0 : request.reserveFlag());
        transaction.setReserveAmount(request.reserveAmount());
        transaction.setApprovalReference(blankToNull(request.approvalReference()));
        transaction.setRefundReason(blankToNull(request.refundReason()));
        transaction.setRemark(blankToNull(request.remark()));
        transaction.setReviewerUserId(null);
        transaction.setReviewerName(null);
        transaction.setReviewedAt(null);
        transaction.setReviewComment(null);
        transaction.setConfirmedBy(null);
        transaction.setConfirmedName(null);
        transaction.setConfirmedAt(null);
        markDirectSave(transaction, context, request.occurredAt());
        EntityFillUtils.fillAuditFields(transaction, context, false);
        transactions.updateById(transaction);
        if (invoiceId == null && StringUtils.hasText(previousInvoiceId)) {
            // MyBatis-Plus 默认跳过空字段，更正为未开票时必须显式解除原关联。
            transactions.update(null, new LambdaUpdateWrapper<CaseFinanceTransaction>()
                    .eq(CaseFinanceTransaction::getId, transaction.getId())
                    .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                    .eq(CaseFinanceTransaction::getCaseId, row.getId())
                    .eq(CaseFinanceTransaction::getDeleteFlag, 0)
                    .set(CaseFinanceTransaction::getInvoiceId, null));
        }

        if (legacyPending) notifications.complete(transaction, context);
        syncInvoiceVoidStatus(row, transaction.getInvoiceId(), context);
        if (!Objects.equals(previousInvoiceId, transaction.getInvoiceId())) {
            syncInvoiceVoidStatus(row, previousInvoiceId, context);
        }
        recalculateSummary(row, context);
        saveAction(row, transaction, context, "updated", changeDescription);
        updateCaseRevision(row, context);
        return buildDetail(row, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseFinanceDetailVO deleteTransaction(CaseFinanceRequest.DeleteTransaction request, RequestContext context) {
        if (!reviewAccess.isFinanceManager(context)) {
            throw new IllegalArgumentException("仅当前租户财务主管可删除案件收支明细");
        }
        CaseRecord row = access.require(request.caseId(), context, true, null);
        requireRevision(row, request.revision());
        requireReceiptStatus(row);
        CaseFinanceTransaction transaction = transactions.selectOne(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getId, request.transactionId())
                .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .in(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.ALL_SUBMIT_TYPES)
                .eq(CaseFinanceTransaction::getDeleteFlag, 0)
                .last("FOR UPDATE"));
        if (transaction == null) throw new IllegalArgumentException("案件收支明细不存在");
        if (isInvoiced(transaction)) {
            throw new IllegalArgumentException("已开票的收支明细不可编辑或删除");
        }

        String transactionType = transaction.getTransactionType();
        String deletionNote = "删除" + financeTransactionLabel(transactionType) + "明细，金额 "
                + Objects.toString(transaction.getAmount(), "0") + " 元"
                + (transaction.getVoidAmount() == null ? "" : "，退票金额 " + transaction.getVoidAmount() + " 元");
        notifications.complete(transaction, context);
        EntityFillUtils.fillDeleteFields(transaction, context.getUsername());
        transactions.updateById(transaction);
        syncInvoiceVoidStatus(row, transaction.getInvoiceId(), context);
        recalculateSummary(row, context);
        saveAction(row, transaction, context, "deleted", deletionNote);
        updateCaseRevision(row, context);
        return buildDetail(row, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseFinanceDetailVO reviewTransaction(CaseFinanceRequest.ReviewTransaction request, RequestContext context) {
        if (!reviewAccess.isFinanceManager(context)) {
            throw new IllegalArgumentException("仅当前租户财务主管可审核财务申请");
        }
        CaseRecord row = access.require(request.caseId(), context, true, null);
        CaseFinanceTransaction transaction = transactions.selectOne(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getId, request.transactionId())
                .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .in(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.ALL_SUBMIT_TYPES)
                .eq(CaseFinanceTransaction::getDeleteFlag, 0));
        if (transaction == null) {
            throw new IllegalArgumentException("财务申请记录不存在");
        }
        if (CaseFinanceRules.APPROVED.equals(transaction.getApprovalStatus())
                || (transaction.getApprovalStatus() == null && CaseFinanceRules.CONFIRMED.equals(transaction.getTransactionStatus()))) {
            return buildDetail(row, context);
        }
        if (!CaseFinanceRules.PENDING.equals(transaction.getApprovalStatus())
                && !(transaction.getApprovalStatus() == null && CaseFinanceRules.PENDING.equals(transaction.getTransactionStatus()))) {
            throw new IllegalArgumentException("该财务申请已处理，不能重复审核");
        }
        requireRevision(row, request.revision());
        if (CaseRules.CANCELED.equals(row.getCaseStatus())) {
            throw new IllegalArgumentException("案件已作废，不能审核财务申请");
        }
        LocalDateTime now = LocalDateTime.now();
        String comment = blankToNull(request.comment());
        if ("reject".equals(request.result())) {
            if (comment == null) throw new IllegalArgumentException("请填写不通过原因");
            transaction.setApprovalStatus(CaseFinanceRules.REJECTED);
            transaction.setTransactionStatus(CaseFinanceRules.REJECTED);
            transaction.setSettlementStatus(CaseFinanceRules.SETTLEMENT_CANCELED);
        } else {
            transaction.setApprovalStatus(CaseFinanceRules.APPROVED);
            transaction.setTransactionStatus(CaseFinanceRules.CONFIRMED);
            if (CaseFinanceRules.RECEIPT.equals(transaction.getTransactionType())
                    || CaseFinanceRules.INVOICE_VOID.equals(transaction.getTransactionType())) {
                transaction.setSettlementStatus(CaseFinanceRules.COMPLETED);
                if (transaction.getOccurredAt() == null) transaction.setOccurredAt(now);
            } else {
            transaction.setSettlementStatus(CaseFinanceRules.SETTLEMENT_PENDING);
                transaction.setOccurredAt(null);
            }
        }
        transaction.setReviewerUserId(context.getUserId());
        transaction.setReviewerName(reviewAccess.operatorName(context));
        transaction.setReviewedAt(now);
        transaction.setReviewComment(comment);
        transaction.setConfirmedBy(context.getUserId());
        transaction.setConfirmedName(reviewAccess.operatorName(context));
        transaction.setConfirmedAt(now);
        EntityFillUtils.fillAuditFields(transaction, context, false);
        transactions.updateById(transaction);

        if (CaseFinanceRules.APPROVED.equals(transaction.getApprovalStatus())
                && CaseFinanceRules.INVOICE_VOID.equals(transaction.getTransactionType())) {
            markInvoiceVoidedIfFullyVoided(row, transaction, context);
        }
        if (CaseFinanceRules.APPROVED.equals(transaction.getApprovalStatus())
                && CaseFinanceRules.COMPLETED.equals(transaction.getSettlementStatus())) {
            recalculateSummary(row, context);
        }
        notifications.complete(transaction, context);
        saveAction(row, transaction, context, "reviewed", comment);
        updateCaseRevision(row, context);
        return buildDetail(row, context);
    }

    /** 兼容原收款请求包装，内部统一经过财务交易审核流程。 */
    public CaseFinanceDetailVO submitReceipt(CaseFinanceRequest.SubmitReceipt request, RequestContext context) {
        var transaction = new CaseFinanceRequest.SubmitTransaction(request.caseId(), request.revision(),
                request.transactionType(), request.amount(), request.feeType(), request.counterpartyName(),
                request.accountNumberSnapshot(), request.bankName(), request.occurredAt(), request.paymentMethod(),
                request.invoiceStatus(), request.invoiceId(), request.voidAmount(), null, request.reserveAmount(),
                request.approvalReference(), request.refundReason(), request.idempotencyKey(), request.remark());
        return submitTransaction(transaction, context);
    }

    /** 旧确认接口只处理收费流水，避免调用方误把退费或退票申请当成收款确认。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseFinanceDetailVO confirmReceipt(CaseFinanceRequest.LegacyConfirmReceipt request, RequestContext context) {
        if (!reviewAccess.isFinanceManager(context)) {
            throw new IllegalArgumentException("仅当前租户财务主管可确认收款");
        }
        CaseRecord row = access.require(request.caseId(), context, true, null);
        CaseFinanceTransaction transaction = transactions.selectOne(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getId, request.transactionId())
                .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .eq(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.RECEIPT)
                .eq(CaseFinanceTransaction::getDeleteFlag, 0));
        if (transaction == null || !CaseFinanceRules.RECEIPT.equals(transaction.getTransactionType())) {
            throw new IllegalArgumentException("收款记录不存在");
        }
        return reviewTransaction(new CaseFinanceRequest.ReviewTransaction(request.caseId(), request.revision(),
                request.transactionId(), "approve", null), context);
    }

    /** 旧版审核协议保留拒绝能力，但只允许操作收费记录。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseFinanceDetailVO confirmReceipt(CaseFinanceRequest.ConfirmReceipt request, RequestContext context) {
        if (!reviewAccess.isFinanceManager(context)) {
            throw new IllegalArgumentException("仅当前租户财务主管可确认收款");
        }
        CaseRecord row = access.require(request.caseId(), context, true, null);
        CaseFinanceTransaction transaction = transactions.selectOne(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getId, request.transactionId())
                .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .eq(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.RECEIPT)
                .eq(CaseFinanceTransaction::getDeleteFlag, 0));
        if (transaction == null || !CaseFinanceRules.RECEIPT.equals(transaction.getTransactionType())) {
            throw new IllegalArgumentException("收款记录不存在");
        }
        return reviewTransaction(new CaseFinanceRequest.ReviewTransaction(request.caseId(), request.revision(),
                request.transactionId(), request.result(), request.comment()), context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseFinanceDetailVO completeTransaction(CaseFinanceRequest.CompleteTransaction request, RequestContext context) {
        if (!reviewAccess.isFinanceManager(context)) {
            throw new IllegalArgumentException("仅当前租户财务主管可登记退款完成");
        }
        CaseRecord row = access.require(request.caseId(), context, true, null);
        CaseFinanceTransaction transaction = transactions.selectOne(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getId, request.transactionId())
                .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .in(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.REFUND, CaseFinanceRules.INVOICE_REFUND)
                .eq(CaseFinanceTransaction::getDeleteFlag, 0));
        if (transaction == null) throw new IllegalArgumentException("退款申请记录不存在");
        if (CaseFinanceRules.COMPLETED.equals(transaction.getSettlementStatus())) return buildDetail(row, context);
        if (!CaseFinanceRules.APPROVED.equals(transaction.getApprovalStatus())
                || !CaseFinanceRules.PENDING.equals(transaction.getSettlementStatus())) {
            throw new IllegalArgumentException("仅已批准且待退款的记录可登记完成");
        }
        requireRevision(row, request.revision());
        transaction.setSettlementStatus(CaseFinanceRules.COMPLETED);
        transaction.setOccurredAt(request.occurredAt());
        transaction.setConfirmedBy(context.getUserId());
        transaction.setConfirmedName(reviewAccess.operatorName(context));
        transaction.setConfirmedAt(LocalDateTime.now());
        EntityFillUtils.fillAuditFields(transaction, context, false);
        transactions.updateById(transaction);
        recalculateSummary(row, context);
        markInvoiceVoidedIfFullyVoided(row, transaction, context);
        saveAction(row, transaction, context, "completed", "财务主管登记退款完成");
        updateCaseRevision(row, context);
        return buildDetail(row, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseFinanceDetailVO completeReservePayment(CaseFinanceRequest.CompleteReservePayment request, RequestContext context) {
        if (!reviewAccess.isFinanceManager(context)) {
            throw new IllegalArgumentException("仅当前租户财务主管可登记发票分配支付");
        }
        CaseRecord row = access.require(request.caseId(), context, true, null);
        boolean reserve = !Boolean.FALSE.equals(request.reserveFlag());
        String paymentType = reserve ? CaseFinanceRules.RESERVE_PAYMENT : CaseFinanceRules.ALLOCATION_PAYMENT;
        String key = blankToNull(request.idempotencyKey());
        CaseFinanceTransaction previous = key == null ? null : findByIdempotency(row, key);
        if (previous != null) {
            if (!Objects.equals(previous.getApplicantUserId(), context.getUserId())
                    || !Objects.equals(previous.getAllocationId(), request.allocationId())
                    || !Objects.equals(previous.getTransactionType(), paymentType)
                    || previous.getAmount().compareTo(request.amount()) != 0
                    || !Objects.equals(previous.getOccurredAt(), request.occurredAt())
                    || !Objects.equals(blankToNull(previous.getRemark()), blankToNull(request.remark()))) {
                throw new IllegalArgumentException("该幂等键已用于其他财务登记");
            }
            return buildDetail(row, context);
        }
        requireRevision(row, request.revision());
        if (CaseRules.CANCELED.equals(row.getCaseStatus()) || CaseRules.isReadOnlyCaseStatus(row.getCaseStatus())) {
            throw new IllegalArgumentException("案件当前不能登记发票分配支付");
        }
        CaseInvoiceAllocation allocation = invoiceAllocations.selectOne(new LambdaQueryWrapper<CaseInvoiceAllocation>()
                .eq(CaseInvoiceAllocation::getId, request.allocationId())
                .eq(CaseInvoiceAllocation::getTenantId, context.getTenantId())
                .eq(CaseInvoiceAllocation::getCaseId, row.getId())
                .eq(CaseInvoiceAllocation::getDeleteFlag, 0)
                .last("FOR UPDATE"));
        if (allocation == null) throw new IllegalArgumentException("案件发票分配记录不存在");
        CaseInvoice invoice = invoices.selectOne(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getId, allocation.getInvoiceId())
                .eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId())
                .in(CaseInvoice::getInvoiceStatus, "approved", "issued")
                .eq(CaseInvoice::getDeleteFlag, 0));
        if (invoice == null) throw new IllegalArgumentException("仅已审核通过或已开具发票可登记支付");
        BigDecimal payable = allocation.getReservePayable() == null ? BigDecimal.ZERO : allocation.getReservePayable();
        BigDecimal paid = allocation.getReservePaid() == null ? BigDecimal.ZERO : allocation.getReservePaid();
        BigDecimal voidedAmount = transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                        .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                        .eq(CaseFinanceTransaction::getCaseId, row.getId())
                        .eq(CaseFinanceTransaction::getInvoiceId, invoice.getId())
                        .in(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.INVOICE_VOID, CaseFinanceRules.INVOICE_REFUND)
                        .eq(CaseFinanceTransaction::getDeleteFlag, 0)).stream()
                .filter(this::isCompleted)
                .map(item -> item.getVoidAmount() == null ? BigDecimal.ZERO : item.getVoidAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        payable = CaseInvoicePaymentBalance.afterVoids(invoice, payable, voidedAmount);
        List<CaseFinanceTransaction> payments = transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .eq(CaseFinanceTransaction::getAllocationId, allocation.getId())
                .in(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.RESERVE_PAYMENT, CaseFinanceRules.ALLOCATION_PAYMENT)
                .eq(CaseFinanceTransaction::getDeleteFlag, 0));
        BigDecimal recordedReserve = sumCompleted(payments, CaseFinanceRules.RESERVE_PAYMENT);
        paid = paid.max(recordedReserve);
        BigDecimal regularPaid = sumCompleted(payments, CaseFinanceRules.ALLOCATION_PAYMENT);
        BigDecimal totalPayable = CaseInvoicePaymentBalance.afterVoids(invoice, allocation.getPayableTotal(), voidedAmount);
        var balance = CaseInvoicePaymentBalance.of(totalPayable, payable, regularPaid, paid);
        BigDecimal remaining = reserve ? balance.remainingReserve() : balance.remainingRegular();
        if (request.amount().compareTo(remaining) > 0) {
            throw new IllegalArgumentException(reserve ? "支付金额不能超过该分配主体的未付预留款"
                    : "支付金额不能超过该分配主体的未付普通款");
        }

        allocation.setReservePaid(reserve ? paid.add(request.amount()) : paid);
        EntityFillUtils.fillAuditFields(allocation, context, false);
        invoiceAllocations.updateById(allocation);

        LocalDateTime now = LocalDateTime.now();
        CaseFinanceTransaction payment = new CaseFinanceTransaction();
        payment.setId(IdWorker.getIdStr());
        payment.setTenantId(context.getTenantId());
        payment.setCaseId(row.getId());
        payment.setInvoiceId(invoice.getId());
        payment.setAllocationId(allocation.getId());
        payment.setTransactionType(paymentType);
        payment.setTransactionStatus(CaseFinanceRules.CONFIRMED);
        payment.setApprovalStatus(CaseFinanceRules.APPROVED);
        payment.setSettlementStatus(CaseFinanceRules.SETTLEMENT_COMPLETED);
        payment.setCounterpartyName(allocation.getSubjectName());
        payment.setAmount(request.amount());
        payment.setReserveAmount(reserve ? request.amount() : BigDecimal.ZERO);
        payment.setReserveFlag(reserve ? 1 : 0);
        payment.setIdempotencyKey(key);
        payment.setOccurredAt(request.occurredAt());
        payment.setApplicantUserId(context.getUserId());
        payment.setApplicantName(reviewAccess.operatorName(context));
        payment.setReviewerUserId(context.getUserId());
        payment.setReviewerName(reviewAccess.operatorName(context));
        payment.setReviewedAt(now);
        payment.setConfirmedBy(context.getUserId());
        payment.setConfirmedName(reviewAccess.operatorName(context));
        payment.setConfirmedAt(now);
        payment.setRemark(blankToNull(request.remark()));
        EntityFillUtils.fillAuditFields(payment, context, true);
        transactions.insert(payment);

        recalculateSummary(row, context);
        saveAction(row, payment, context, "completed", request.remark());
        updateCaseRevision(row, context);
        return buildDetail(row, context);
    }

    /** 案件编辑权限和办理范围共同限制收款申请，管理员使用同租户的既有例外。 */
    private void requireCanSubmit(CaseRecord row, RequestContext context, String transactionType) {
        if (!reviewAccess.isFinanceManager(context)) {
            throw new IllegalArgumentException("仅当前租户财务主管可新增案件收支明细");
        }
    }

    /** 财务明细保存即生效，不进入审核或退款完成待办。 */
    private void markDirectSave(CaseFinanceTransaction transaction, RequestContext context,
                                LocalDateTime occurredAt) {
        LocalDateTime savedAt = LocalDateTime.now();
        transaction.setTransactionStatus(CaseFinanceRules.CONFIRMED);
        transaction.setApprovalStatus(CaseFinanceRules.APPROVED);
        transaction.setSettlementStatus(CaseFinanceRules.SETTLEMENT_COMPLETED);
        transaction.setOccurredAt(occurredAt == null ? savedAt : occurredAt);
        transaction.setConfirmedBy(context.getUserId());
        transaction.setConfirmedName(reviewAccess.operatorName(context));
        transaction.setConfirmedAt(savedAt);
    }

    /** 对更正字段逐项留存修改前后值，便于财务复核历史变更。 */
    private String describeChanges(CaseFinanceTransaction item, CaseFinanceRequest.UpdateTransaction request) {
        Map<String, String[]> changes = new LinkedHashMap<>();
        addChange(changes, "金额", item.getAmount(), request.amount());
        addChange(changes, "费用类型", item.getFeeType(), request.feeType());
        addChange(changes, "往来单位", item.getCounterpartyName(), request.counterpartyName());
        addSensitiveChange(changes, "银行账号", item.getAccountNumberSnapshot(), request.accountNumberSnapshot());
        addChange(changes, "开户行", item.getBankName(), request.bankName());
        addChange(changes, "发生时间", item.getOccurredAt(), request.occurredAt());
        addChange(changes, "支付方式", item.getPaymentMethod(), request.paymentMethod());
        String invoiceStatus = resolveInvoiceStatus(item.getTransactionType(), request.invoiceStatus(), request.invoiceId());
        addChange(changes, "发票状态", item.getInvoiceStatus(), invoiceStatus);
        addChange(changes, "关联发票", item.getInvoiceId(), resolveInvoiceId(item.getTransactionType(), invoiceStatus, request.invoiceId()));
        addChange(changes, "退票金额", item.getVoidAmount(), request.voidAmount());
        addChange(changes, "预留标志", item.getReserveFlag(), request.reserveFlag());
        addChange(changes, "预留金额", item.getReserveAmount(), request.reserveAmount());
        addChange(changes, "审批编号", item.getApprovalReference(), request.approvalReference());
        addChange(changes, "退款原因", item.getRefundReason(), request.refundReason());
        addChange(changes, "备注", item.getRemark(), request.remark());
        String details = changes.entrySet().stream()
                .map(entry -> entry.getKey() + "：" + displayValue(entry.getValue()[0]) + " → " + displayValue(entry.getValue()[1]))
                .collect(java.util.stream.Collectors.joining("；"));
        if (details.isEmpty()) details = "未发生字段变更";
        return details.length() <= 1900 ? details : details.substring(0, 1900) + "…";
    }

    private void addChange(Map<String, String[]> changes, String name, Object previous, Object next) {
        if (previous instanceof BigDecimal previousAmount && next instanceof BigDecimal nextAmount
                && previousAmount.compareTo(nextAmount) == 0) return;
        if (Objects.equals(previous, next)) return;
        changes.put(name, new String[]{Objects.toString(previous, null), Objects.toString(next, null)});
    }

    private void addSensitiveChange(Map<String, String[]> changes, String name, String previous, String next) {
        if (Objects.equals(previous, next)) return;
        changes.put(name, new String[]{maskAccountNumber(previous), maskAccountNumber(next)});
    }

    private String displayValue(String value) {
        return value == null || value.isBlank() ? "空" : value;
    }

    private String financeTransactionLabel(String transactionType) {
        return switch (transactionType) {
            case CaseFinanceRules.RECEIPT -> "收费";
            case CaseFinanceRules.REFUND -> "退费";
            case CaseFinanceRules.INVOICE_VOID -> "退票";
            case CaseFinanceRules.INVOICE_REFUND -> "退票退费";
            default -> "财务收支";
        };
    }

    /** 发票退票流水删除或更正后重新计算票据是否已全部退票。 */
    private void syncInvoiceVoidStatus(CaseRecord row, String invoiceId, RequestContext context) {
        if (!StringUtils.hasText(invoiceId)) return;
        CaseInvoice invoice = invoices.selectOne(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getId, invoiceId)
                .eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId())
                .eq(CaseInvoice::getDeleteFlag, 0));
        if (invoice == null || invoice.getInvoiceAmount() == null) return;
        BigDecimal voidTotal = transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                        .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                        .eq(CaseFinanceTransaction::getCaseId, row.getId())
                        .eq(CaseFinanceTransaction::getInvoiceId, invoice.getId())
                        .in(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.INVOICE_VOID, CaseFinanceRules.INVOICE_REFUND)
                        .eq(CaseFinanceTransaction::getDeleteFlag, 0)).stream()
                .filter(this::isCompleted)
                .map(item -> item.getVoidAmount() == null ? item.getAmount() : item.getVoidAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean fullyVoided = voidTotal.compareTo(invoice.getInvoiceAmount()) >= 0;
        if (fullyVoided && !"voided".equals(invoice.getInvoiceStatus())) {
            invoice.setInvoiceStatus("voided");
            invoice.setVoidedAt(LocalDateTime.now());
        } else if (!fullyVoided && "voided".equals(invoice.getInvoiceStatus())) {
            invoice.setInvoiceStatus("issued");
            invoice.setVoidedAt(null);
        } else {
            return;
        }
        EntityFillUtils.fillAuditFields(invoice, context, false);
        invoices.updateById(invoice);
    }

    /** 状态校验由服务端执行，不能依赖前端按钮可见性。 */
    private void requireReceiptStatus(CaseRecord row) {
        if (!CaseFinanceRules.SUBMIT_STATUSES.contains(row.getCaseStatus())) {
            throw new IllegalArgumentException("案件当前不能办理财务收支申请");
        }
    }

    /** 按申请类型校验必要资料，并阻止退款或退票金额超过案件可处理余额。 */
    private void validateTransaction(CaseFinanceRequest.SubmitTransaction request, CaseRecord row,
                                     RequestContext context, String type) {
        validateTransaction(request, row, context, type, null);
    }

    /** 同一笔交易更正时从金额限额中排除旧申请，避免旧值重复占用余额。 */
    private void validateTransaction(CaseFinanceRequest.SubmitTransaction request, CaseRecord row,
                                     RequestContext context, String type, String excludedTransactionId) {
        if (CaseFinanceRules.INVOICE_VOID.equals(type)) {
            if (request.amount().signum() != 0) throw new IllegalArgumentException("退票申请不涉及现金退款，金额请填0并录入退票金额");
        } else if (request.amount().signum() <= 0) {
            throw new IllegalArgumentException("金额必须大于0");
        }
        if (CaseFinanceRules.RECEIPT.equals(type)) {
            if (!CaseFinanceRules.LAWYER_FEE.equals(request.feeType())) {
                throw new IllegalArgumentException("请选择有效费用类型");
            }
            if (StringUtils.hasText(request.counterpartyName()) && request.counterpartyName().trim().length() > 200) {
                throw new IllegalArgumentException("付款方名称最多200字");
            }
            String invoiceStatus = resolveInvoiceStatus(type, request.invoiceStatus(), request.invoiceId());
            String invoiceId = resolveInvoiceId(type, invoiceStatus, request.invoiceId());
            if (CaseFinanceRules.INVOICE_ISSUED.equals(invoiceStatus)) {
                if (invoiceId == null) throw new IllegalArgumentException("已开票时请选择关联发票");
                requireAvailableInvoiceReceipt(row, context, invoiceId, request.amount(), excludedTransactionId);
            }
            return;
        }
        if (!StringUtils.hasText(request.refundReason())) {
            throw new IllegalArgumentException("请填写退费或退票原因");
        }
        if (CaseFinanceRules.REFUND.equals(type) || CaseFinanceRules.INVOICE_REFUND.equals(type)) {
            if (!StringUtils.hasText(request.counterpartyName())
                    || !StringUtils.hasText(request.accountNumberSnapshot())
                    || !StringUtils.hasText(request.bankName())) {
                throw new IllegalArgumentException("请填写收款方名称、银行卡号和开户行");
            }
        }
        if (CaseFinanceRules.REFUND.equals(type) && StringUtils.hasText(request.invoiceId())) {
            CaseInvoice invoice = invoices.selectOne(new LambdaQueryWrapper<CaseInvoice>()
                    .eq(CaseInvoice::getId, request.invoiceId())
                    .eq(CaseInvoice::getTenantId, context.getTenantId())
                    .eq(CaseInvoice::getCaseId, row.getId())
                    .in(CaseInvoice::getInvoiceStatus, "approved", "issued")
                    .eq(CaseInvoice::getDeleteFlag, 0));
            if (invoice == null) throw new IllegalArgumentException("关联发票不存在、未通过审核或不属于本案");
        }
        if (CaseFinanceRules.INVOICE_VOID.equals(type) || CaseFinanceRules.INVOICE_REFUND.equals(type)) {
            requireInvoiceVoidAmount(row, context, request, excludedTransactionId);
        }
    }

    /** 兼容历史收费未传开票状态的调用，按已有发票关联推断开票情况。 */
    private String resolveInvoiceStatus(String type, String status, String invoiceId) {
        String normalized = blankToNull(status);
        if (!CaseFinanceRules.RECEIPT.equals(type)) return normalized;
        if (normalized == null) {
            return StringUtils.hasText(invoiceId) ? CaseFinanceRules.INVOICE_ISSUED : CaseFinanceRules.INVOICE_UNISSUED;
        }
        if (!CaseFinanceRules.INVOICE_ISSUED.equals(normalized)
                && !CaseFinanceRules.INVOICE_UNISSUED.equals(normalized)) {
            throw new IllegalArgumentException("请选择有效开票情况");
        }
        return normalized;
    }

    /** 已开票明细禁止更正或删除，历史收费缺少开票状态时沿用发票关联推断。 */
    private boolean isInvoiced(CaseFinanceTransaction transaction) {
        return CaseFinanceRules.INVOICE_ISSUED.equals(resolveInvoiceStatus(transaction.getTransactionType(),
                transaction.getInvoiceStatus(), transaction.getInvoiceId()));
    }

    /** 未开票收费不保存发票关联，避免隐藏字段携带旧值继续占用票额。 */
    private String resolveInvoiceId(String type, String status, String invoiceId) {
        if (CaseFinanceRules.RECEIPT.equals(type)
                && CaseFinanceRules.INVOICE_UNISSUED.equals(resolveInvoiceStatus(type, status, invoiceId))) {
            return null;
        }
        return blankToNull(invoiceId);
    }

    /** 在案件行锁下读取最新关联收费，按原始收费金额占用发票额度，退款不释放额度。 */
    private void requireAvailableInvoiceReceipt(CaseRecord row, RequestContext context, String invoiceId,
                                                BigDecimal amount, String excludedTransactionId) {
        CaseInvoice invoice = invoices.selectOne(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getId, invoiceId)
                .eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId())
                .in(CaseInvoice::getInvoiceStatus, CaseFinanceRules.APPROVED, CaseFinanceRules.INVOICE_ISSUED)
                .eq(CaseInvoice::getDeleteFlag, 0)
                .last("FOR UPDATE"));
        if (invoice == null) throw new IllegalArgumentException("关联发票不存在、未通过审核或不属于本案");
        if (excludedTransactionId != null && !invoices.selectList(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId())
                .eq(CaseInvoice::getInvoiceStatus, CaseFinanceRules.PENDING)
                .eq(CaseInvoice::getDeleteFlag, 0)
                .apply("JSON_CONTAINS(IF(JSON_VALID(receipt_ids), receipt_ids, '[]'), JSON_QUOTE({0}))", excludedTransactionId)
                .last("FOR UPDATE")).isEmpty()) {
            throw new IllegalArgumentException("该收费已被待审核发票申请占用，请先完成原申请审核");
        }
        BigDecimal allocated = transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                        .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                        .eq(CaseFinanceTransaction::getCaseId, row.getId())
                        .eq(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.RECEIPT)
                        .eq(CaseFinanceTransaction::getInvoiceId, invoiceId)
                        .eq(CaseFinanceTransaction::getDeleteFlag, 0)
                        .last("FOR UPDATE")).stream()
                .filter(item -> !Objects.equals(item.getId(), excludedTransactionId))
                .filter(this::occupiesReceiptAmount)
                .map(CaseFinanceTransaction::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (invoice.getInvoiceAmount() == null || amount.compareTo(invoice.getInvoiceAmount().subtract(allocated)) > 0) {
            throw new IllegalArgumentException("收款金额不能超过关联发票的剩余可关联金额");
        }
    }

    /** 待确认、已批准及历史已入账收费占用额度，已驳回或已取消收费不占用。 */
    private boolean occupiesReceiptAmount(CaseFinanceTransaction transaction) {
        return !CaseFinanceRules.SETTLEMENT_CANCELED.equals(transaction.getSettlementStatus())
                && (isPending(transaction) || isApproved(transaction));
    }

    /** 将退票申请金额与voidAmount统一为一份持久化金额。 */
    private BigDecimal resolveVoidAmount(CaseFinanceRequest.SubmitTransaction request) {
        if (!CaseFinanceRules.INVOICE_VOID.equals(request.transactionType())
                && !CaseFinanceRules.INVOICE_REFUND.equals(request.transactionType())) return null;
        return request.voidAmount();
    }

    private void requireRevision(CaseRecord row, Long revision) {
        if (!Objects.equals(row.getRevision(), revision)) {
            throw new IllegalArgumentException("案件已更新，请刷新后重试");
        }
    }

    /** 在锁定案件期间扣除待确认和已入账律师费，避免并发申请超过应收。 */
    private void requireAvailableAmount(CaseRecord row, BigDecimal amount) {
        requireAvailableAmount(row, amount, null);
    }

    private void requireAvailableAmount(CaseRecord row, BigDecimal amount, String excludedTransactionId) {
        BigDecimal receivable = toSummaryVO(null, row).getCumulativeReceivable();
        BigDecimal reserved = transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getTenantId, row.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .eq(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.RECEIPT)
                .eq(CaseFinanceTransaction::getDeleteFlag, 0)
                .last("FOR UPDATE")).stream()
                .filter(item -> !Objects.equals(item.getId(), excludedTransactionId))
                .filter(this::occupiesReceiptAmount)
                .map(CaseFinanceTransaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount.compareTo(receivable.subtract(reserved)) > 0) {
            throw new IllegalArgumentException("本期收款金额不能超过未收及未申请金额");
        }
    }

    /** 待审或已批准的未退金额也占用可退款余额，避免重复申请和并发超额退款。 */
    private void requireAvailableRefund(CaseRecord row, BigDecimal amount) {
        requireAvailableRefund(row, amount, null);
    }

    private void requireAvailableRefund(CaseRecord row, BigDecimal amount, String excludedTransactionId) {
        List<CaseFinanceTransaction> records = transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getTenantId, row.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .eq(CaseFinanceTransaction::getDeleteFlag, 0));
        BigDecimal received = sumCompleted(records, CaseFinanceRules.RECEIPT);
        BigDecimal completedRefund = records.stream()
                .filter(item -> !Objects.equals(item.getId(), excludedTransactionId))
                .filter(item -> CaseFinanceRules.REFUND.equals(item.getTransactionType())
                        || CaseFinanceRules.INVOICE_REFUND.equals(item.getTransactionType()))
                .filter(this::isCompleted)
                .map(CaseFinanceTransaction::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal reservedRefund = records.stream()
                .filter(item -> !Objects.equals(item.getId(), excludedTransactionId))
                .filter(item -> CaseFinanceRules.REFUND.equals(item.getTransactionType())
                        || CaseFinanceRules.INVOICE_REFUND.equals(item.getTransactionType()))
                .filter(item -> !isCompleted(item) && (isPending(item) || isApproved(item)))
                .map(CaseFinanceTransaction::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount.compareTo(received.subtract(completedRefund).subtract(reservedRefund)) > 0) {
            throw new IllegalArgumentException("退款金额不能超过案件当前可退金额");
        }
    }

    /** 关联发票的退款不得超过该票已完成收款扣除已批准及待审退款后的余额。 */
    private void requireAvailableInvoiceRefund(CaseRecord row, String invoiceId, BigDecimal amount,
                                               RequestContext context) {
        requireAvailableInvoiceRefund(row, invoiceId, amount, context, null);
    }

    private void requireAvailableInvoiceRefund(CaseRecord row, String invoiceId, BigDecimal amount,
                                               RequestContext context, String excludedTransactionId) {
        List<CaseFinanceTransaction> invoiceTransactions = transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .eq(CaseFinanceTransaction::getInvoiceId, invoiceId)
                .eq(CaseFinanceTransaction::getDeleteFlag, 0));
        BigDecimal received = sumCompleted(invoiceTransactions, CaseFinanceRules.RECEIPT);
        BigDecimal completedRefund = invoiceTransactions.stream()
                .filter(item -> !Objects.equals(item.getId(), excludedTransactionId))
                .filter(item -> CaseFinanceRules.REFUND.equals(item.getTransactionType())
                        || CaseFinanceRules.INVOICE_REFUND.equals(item.getTransactionType()))
                .filter(this::isCompleted)
                .map(CaseFinanceTransaction::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal refunded = invoiceTransactions.stream()
                .filter(item -> !Objects.equals(item.getId(), excludedTransactionId))
                .filter(item -> CaseFinanceRules.REFUND.equals(item.getTransactionType())
                        || CaseFinanceRules.INVOICE_REFUND.equals(item.getTransactionType()))
                .filter(item -> !isCompleted(item) && (isPending(item) || isApproved(item)))
                .map(CaseFinanceTransaction::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount.compareTo(received.subtract(completedRefund).subtract(refunded)) > 0) {
            throw new IllegalArgumentException("退款金额不能超过该发票当前可退金额");
        }
    }

    /** 退票须关联已开具发票，同一张发票的待审、已批准及已完成作废金额均不可重复使用。 */
    private void requireInvoiceVoidAmount(CaseRecord row, RequestContext context,
                                          CaseFinanceRequest.SubmitTransaction request) {
        requireInvoiceVoidAmount(row, context, request, null);
    }

    private void requireInvoiceVoidAmount(CaseRecord row, RequestContext context,
                                          CaseFinanceRequest.SubmitTransaction request, String excludedTransactionId) {
        if (!StringUtils.hasText(request.invoiceId())) throw new IllegalArgumentException("请选择关联发票");
        BigDecimal voidAmount = resolveVoidAmount(request);
        if (voidAmount == null || voidAmount.signum() <= 0) throw new IllegalArgumentException("请输入有效退票金额");
        CaseInvoice invoice = invoices.selectOne(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getId, request.invoiceId())
                .eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId())
                .in(CaseInvoice::getInvoiceStatus, "issued", "voided")
                .eq(CaseInvoice::getDeleteFlag, 0));
        if (invoice == null) throw new IllegalArgumentException("关联发票不存在或尚未开具");
        BigDecimal previousVoids = transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                        .eq(CaseFinanceTransaction::getTenantId, row.getTenantId())
                        .eq(CaseFinanceTransaction::getCaseId, row.getId())
                        .eq(CaseFinanceTransaction::getInvoiceId, invoice.getId())
                        .in(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.INVOICE_VOID, CaseFinanceRules.INVOICE_REFUND)
                        .eq(CaseFinanceTransaction::getDeleteFlag, 0)).stream()
                .filter(item -> !Objects.equals(item.getId(), excludedTransactionId))
                .filter(item -> isPending(item) || isApproved(item))
                .map(item -> item.getVoidAmount() == null ? item.getAmount() : item.getVoidAmount())
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal invoiceAmount = invoice.getInvoiceAmount() == null ? BigDecimal.ZERO : invoice.getInvoiceAmount();
        if (voidAmount.compareTo(invoiceAmount.subtract(previousVoids)) > 0) {
            throw new IllegalArgumentException("退票金额不能超过关联发票的剩余金额");
        }
    }

    /** 全部票面金额均已退票时，将发票状态置为voided，防止累计开票额重复冲减。 */
    private void markInvoiceVoidedIfFullyVoided(CaseRecord row, CaseFinanceTransaction transaction,
                                                RequestContext context) {
        CaseInvoice invoice = invoices.selectOne(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getId, transaction.getInvoiceId())
                .eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId())
                .eq(CaseInvoice::getDeleteFlag, 0));
        if (invoice == null || invoice.getInvoiceAmount() == null) return;
        BigDecimal voidTotal = transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                        .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                        .eq(CaseFinanceTransaction::getCaseId, row.getId())
                        .eq(CaseFinanceTransaction::getInvoiceId, invoice.getId())
                        .in(CaseFinanceTransaction::getTransactionType, CaseFinanceRules.INVOICE_VOID, CaseFinanceRules.INVOICE_REFUND)
                        .eq(CaseFinanceTransaction::getDeleteFlag, 0)).stream()
                .filter(this::isCompleted)
                .map(item -> item.getVoidAmount() == null ? item.getAmount() : item.getVoidAmount())
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (voidTotal.compareTo(invoice.getInvoiceAmount()) < 0) return;
        invoice.setInvoiceStatus("voided");
        invoice.setVoidedAt(LocalDateTime.now());
        EntityFillUtils.fillAuditFields(invoice, context, false);
        invoices.updateById(invoice);
    }

    /** 同一案件主记录由 access.require(..., lock=true) 串行化，再读取幂等键。 */
    private CaseFinanceTransaction findByIdempotency(CaseRecord row, String key) {
        return transactions.selectOne(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getTenantId, row.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .eq(CaseFinanceTransaction::getIdempotencyKey, key)
                .eq(CaseFinanceTransaction::getDeleteFlag, 0));
    }

    /** 使用本案委托人快照记录付款方；缺少委托人资料时回退案件标题。 */
    private String resolveCounterparty(CaseRecord row, RequestContext context) {
        CaseIntakeClient client = intakeClients.selectOne(new LambdaQueryWrapper<CaseIntakeClient>()
                .eq(CaseIntakeClient::getTenantId, row.getTenantId())
                .eq(CaseIntakeClient::getCaseId, row.getId())
                .eq(CaseIntakeClient::getDeleteFlag, 0)
                .orderByAsc(CaseIntakeClient::getCreateTime)
                .last("LIMIT 1"));
        return client != null && StringUtils.hasText(client.getClientNameSnapshot())
                ? client.getClientNameSnapshot() : row.getCaseTitle();
    }

    /** 确认操作生成的财务数据与汇总在同一事务中提交。 */
    private void recalculateSummary(CaseRecord row, RequestContext context) {
        List<CaseFinanceTransaction> all = transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getTenantId, row.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .eq(CaseFinanceTransaction::getDeleteFlag, 0));
        BigDecimal received = sumCompleted(all, CaseFinanceRules.RECEIPT);
        BigDecimal refunded = all.stream()
                .filter(item -> CaseFinanceRules.REFUND.equals(item.getTransactionType())
                        || CaseFinanceRules.INVOICE_REFUND.equals(item.getTransactionType()))
                .filter(this::isCompleted)
                .map(CaseFinanceTransaction::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<CaseInvoice> issuedInvoices = invoices.selectList(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getTenantId, row.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId())
                .eq(CaseInvoice::getInvoiceStatus, "issued")
                .eq(CaseInvoice::getDeleteFlag, 0));
        var issuedInvoiceIds = issuedInvoices.stream().map(CaseInvoice::getId).collect(java.util.stream.Collectors.toSet());
        BigDecimal voided = all.stream()
                .filter(item -> CaseFinanceRules.INVOICE_VOID.equals(item.getTransactionType())
                        || CaseFinanceRules.INVOICE_REFUND.equals(item.getTransactionType()))
                .filter(item -> issuedInvoiceIds.contains(item.getInvoiceId()))
                .filter(this::isCompleted)
                .map(item -> item.getVoidAmount() == null ? item.getAmount() : item.getVoidAmount())
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);

        CaseIntakeFee fee = intakeFees.selectOne(new LambdaQueryWrapper<CaseIntakeFee>()
                .eq(CaseIntakeFee::getTenantId, row.getTenantId())
                .eq(CaseIntakeFee::getCaseId, row.getId())
                .eq(CaseIntakeFee::getDeleteFlag, 0));
        BigDecimal receivable = fee == null ? BigDecimal.ZERO
                : firstNonNull(fee.getCumulativeReceivable(), fee.getTargetAmount());
        BigDecimal issuedGross = issuedInvoices.stream()
                .map(CaseInvoice::getInvoiceAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal invoiced = issuedGross.subtract(voided).max(BigDecimal.ZERO);

        CaseFinanceSummary summary = summaries.selectOne(new LambdaQueryWrapper<CaseFinanceSummary>()
                .eq(CaseFinanceSummary::getTenantId, row.getTenantId())
                .eq(CaseFinanceSummary::getCaseId, row.getId())
                .eq(CaseFinanceSummary::getDeleteFlag, 0));
        boolean creating = summary == null;
        if (creating) {
            summary = new CaseFinanceSummary();
            summary.setId(IdWorker.getIdStr());
            summary.setTenantId(row.getTenantId());
            summary.setCaseId(row.getId());
            summary.setPayableReserve(BigDecimal.ZERO);
            summary.setPaidReserve(BigDecimal.ZERO);
            summary.setSummaryVersion(0L);
        }
        summary.setFeeMethod(fee == null ? null : fee.getFeeMethod());
        summary.setCumulativeReceivable(receivable);
        summary.setCumulativeInvoiced(invoiced);
        summary.setCumulativeReceived(received);
        summary.setCumulativeRefunded(refunded);
        summary.setActualReceived(received.subtract(refunded));
        BigDecimal[] reserve = calculateReserve(all, row, context);
        summary.setPayableReserve(reserve[0]);
        summary.setPaidReserve(reserve[1]);
        summary.setSupplement(fee == null ? null : fee.getSupplement());
        summary.setSummaryVersion(summary.getSummaryVersion() == null ? 1L : summary.getSummaryVersion() + 1);
        summary.setCalculatedAt(LocalDateTime.now());
        EntityFillUtils.fillAuditFields(summary, context, creating);
        if (creating) summaries.insert(summary); else summaries.updateById(summary);
    }

    private BigDecimal sumCompleted(List<CaseFinanceTransaction> records, String type) {
        return records.stream().filter(item -> type.equals(item.getTransactionType()))
                .filter(this::isCompleted)
                .map(CaseFinanceTransaction::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private boolean isPending(CaseFinanceTransaction item) {
        return CaseFinanceRules.PENDING.equals(item.getApprovalStatus())
                || (item.getApprovalStatus() == null && CaseFinanceRules.PENDING.equals(item.getTransactionStatus()));
    }

    private boolean isApproved(CaseFinanceTransaction item) {
        return CaseFinanceRules.APPROVED.equals(item.getApprovalStatus())
                || (item.getApprovalStatus() == null && CaseFinanceRules.CONFIRMED.equals(item.getTransactionStatus()));
    }

    private boolean isRejected(CaseFinanceTransaction item) {
        return CaseFinanceRules.REJECTED.equals(item.getApprovalStatus())
                || (item.getApprovalStatus() == null && CaseFinanceRules.REJECTED.equals(item.getTransactionStatus()));
    }

    private boolean isCompleted(CaseFinanceTransaction item) {
        return CaseFinanceRules.COMPLETED.equals(item.getSettlementStatus())
                || (item.getSettlementStatus() == null && CaseFinanceRules.CONFIRMED.equals(item.getTransactionStatus()));
    }

    private BigDecimal firstNonNull(BigDecimal first, BigDecimal second) {
        if (first != null) return first;
        return second == null ? BigDecimal.ZERO : second;
    }

    /** 仅统计已批准或已开具发票对应的预留款，已作废票不再形成预留义务。 */
    private BigDecimal[] calculateReserve(List<CaseFinanceTransaction> transactionsForCase,
                                          CaseRecord row, RequestContext context) {
        List<CaseInvoice> payableInvoices = invoices.selectList(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId())
                .in(CaseInvoice::getInvoiceStatus, "approved", "issued")
                .eq(CaseInvoice::getDeleteFlag, 0));
        List<CaseInvoiceAllocation> allAllocations = invoiceAllocations.selectList(new LambdaQueryWrapper<CaseInvoiceAllocation>()
                .eq(CaseInvoiceAllocation::getTenantId, context.getTenantId())
                .eq(CaseInvoiceAllocation::getCaseId, row.getId())
                .eq(CaseInvoiceAllocation::getDeleteFlag, 0));
        BigDecimal paid = allAllocations.stream().map(CaseInvoiceAllocation::getReservePaid)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (payableInvoices.isEmpty()) return new BigDecimal[]{BigDecimal.ZERO, paid};
        var invoiceIds = payableInvoices.stream().map(CaseInvoice::getId).toList();
        Map<String, List<CaseInvoiceAllocation>> allocationByInvoice = new java.util.HashMap<>();
        invoiceAllocations.selectList(new LambdaQueryWrapper<CaseInvoiceAllocation>()
                        .eq(CaseInvoiceAllocation::getTenantId, context.getTenantId())
                        .eq(CaseInvoiceAllocation::getCaseId, row.getId())
                        .in(CaseInvoiceAllocation::getInvoiceId, invoiceIds)
                        .eq(CaseInvoiceAllocation::getDeleteFlag, 0))
                .forEach(allocation -> allocationByInvoice.computeIfAbsent(allocation.getInvoiceId(), key -> new java.util.ArrayList<>())
                        .add(allocation));
        BigDecimal payable = BigDecimal.ZERO;
        for (CaseInvoice invoice : payableInvoices) {
            List<CaseInvoiceAllocation> allocations = allocationByInvoice.getOrDefault(invoice.getId(), List.of());
            BigDecimal voidedAmount = transactionsForCase.stream()
                    .filter(item -> invoice.getId().equals(item.getInvoiceId()))
                    .filter(item -> CaseFinanceRules.INVOICE_VOID.equals(item.getTransactionType())
                            || CaseFinanceRules.INVOICE_REFUND.equals(item.getTransactionType()))
                    .filter(this::isCompleted)
                    .map(item -> item.getVoidAmount() == null ? BigDecimal.ZERO : item.getVoidAmount())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal reservePayable = allocations.stream().map(allocation -> CaseInvoicePaymentBalance.afterVoids(
                            invoice, allocation.getReservePayable(), voidedAmount))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            payable = payable.add(reservePayable);
        }
        return new BigDecimal[]{payable, paid};
    }

    /** 以当前已开具发票和完成退票记录动态计算净开票金额。 */
    private BigDecimal calculateInvoiced(List<CaseFinanceTransaction> transactionsForCase,
                                         CaseRecord row, RequestContext context) {
        List<CaseInvoice> issuedInvoices = invoices.selectList(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId())
                .eq(CaseInvoice::getInvoiceStatus, "issued")
                .eq(CaseInvoice::getDeleteFlag, 0));
        var issuedInvoiceIds = issuedInvoices.stream().map(CaseInvoice::getId).collect(java.util.stream.Collectors.toSet());
        BigDecimal gross = issuedInvoices.stream().map(CaseInvoice::getInvoiceAmount)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal voided = transactionsForCase.stream()
                .filter(item -> CaseFinanceRules.INVOICE_VOID.equals(item.getTransactionType())
                        || CaseFinanceRules.INVOICE_REFUND.equals(item.getTransactionType()))
                .filter(item -> issuedInvoiceIds.contains(item.getInvoiceId()))
                .filter(this::isCompleted)
                .map(item -> item.getVoidAmount() == null ? BigDecimal.ZERO : item.getVoidAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return gross.subtract(voided).max(BigDecimal.ZERO);
    }

    /** 追加收款动作审计，交易流水自身继续作为财务事实来源。 */
    private void saveAction(CaseRecord row, CaseFinanceTransaction receipt, RequestContext context,
                            String status, String remark) {
        CaseBusinessAction action = new CaseBusinessAction();
        action.setId(IdWorker.getIdStr());
        action.setTenantId(row.getTenantId());
        action.setCaseId(row.getId());
        action.setStageCode(CaseRules.STAGE_CLOSING);
        action.setActionCode(CaseRules.ACTION_RECEIPT_RECORD);
        action.setActionStatus(status);
        action.setRelatedType(CaseFinanceRules.RELATED_TYPE);
        action.setRelatedId(receipt.getId());
        action.setOperatorUserId(context.getUserId());
        action.setOperatorName(reviewAccess.operatorName(context));
        action.setOperatedAt(LocalDateTime.now());
        action.setRemark(blankToNull(remark));
        EntityFillUtils.fillAuditFields(action, context, true);
        actions.insert(action);
    }

    /** 写入财务动作后递增案件版本，避免客户端旧页面继续覆盖案件操作。 */
    private void updateCaseRevision(CaseRecord row, RequestContext context) {
        long previous = row.getRevision();
        LocalDateTime updatedAt = LocalDateTime.now();
        // The row was locked by this transaction; retain an explicit revision predicate for stale clients.
        int updated = records.update(null, new LambdaUpdateWrapper<CaseRecord>()
                .eq(CaseRecord::getId, row.getId())
                .eq(CaseRecord::getTenantId, context.getTenantId())
                .eq(CaseRecord::getRevision, previous)
                .eq(CaseRecord::getDeleteFlag, 0)
                .set(CaseRecord::getRevision, previous + 1)
                .set(CaseRecord::getUpdateBy, context.getUsername())
                .set(CaseRecord::getUpdateTime, updatedAt));
        if (updated != 1) throw new IllegalArgumentException("案件已更新，请刷新后重试");
        row.setRevision(previous + 1);
        row.setUpdateTime(updatedAt);
    }

    /** 组装财务流水、待收款、发票和主管动作权限。 */
    private CaseFinanceDetailVO buildDetail(CaseRecord row, RequestContext context) {
        boolean limited = isLimitedFinanceViewer(row, context);
        CaseFinanceSummary summary = summaries.selectOne(new LambdaQueryWrapper<CaseFinanceSummary>()
                .eq(CaseFinanceSummary::getTenantId, context.getTenantId())
                .eq(CaseFinanceSummary::getCaseId, row.getId())
                .eq(CaseFinanceSummary::getDeleteFlag, 0));
        List<CaseFinanceTransaction> all = limited ? List.of() : transactions.selectList(new LambdaQueryWrapper<CaseFinanceTransaction>()
                .eq(CaseFinanceTransaction::getTenantId, context.getTenantId())
                .eq(CaseFinanceTransaction::getCaseId, row.getId())
                .eq(CaseFinanceTransaction::getDeleteFlag, 0)
                .orderByDesc(CaseFinanceTransaction::getCreateTime));
        CaseFinanceDetailVO result = new CaseFinanceDetailVO();
        result.setCaseId(row.getId());
        result.setRevision(row.getRevision());
        result.setLimitedFinanceView(limited);
        result.setCanViewFinancialTotals(!limited);
        result.setCurrentUserId(context.getUserId());
        CaseFinanceSummaryVO summaryVO = toSummaryVO(summary, row);
        if (limited) {
            summaryVO.setCumulativeReceivable(null);
            summaryVO.setCumulativeInvoiced(null);
            summaryVO.setCumulativeReceived(null);
            summaryVO.setCumulativeRefunded(null);
            summaryVO.setActualReceived(null);
            summaryVO.setPayableReserve(null);
            summaryVO.setPaidReserve(null);
        } else {
            BigDecimal[] reserve = calculateReserve(all, row, context);
            summaryVO.setPayableReserve(reserve[0]);
            summaryVO.setPaidReserve(reserve[1]);
            summaryVO.setCumulativeInvoiced(calculateInvoiced(all, row, context));
        }
        result.setSummary(summaryVO);
        result.setTransactions(all.stream().filter(item -> !CaseFinanceRules.RESERVE_PAYMENT.equals(item.getTransactionType())
                        && !CaseFinanceRules.ALLOCATION_PAYMENT.equals(item.getTransactionType()))
                .filter(this::isCompleted)
                .map(item -> toTransactionVO(item, context, row)).toList());
        result.setPendingTransactions(all.stream().filter(this::isPending)
                .map(item -> toTransactionVO(item, context, row)).toList());
        result.setApprovedTransactions(all.stream()
                .filter(item -> CaseFinanceRules.APPROVED.equals(item.getApprovalStatus())
                        && CaseFinanceRules.PENDING.equals(item.getSettlementStatus()))
                .map(item -> toTransactionVO(item, context, row)).toList());
        result.setPendingReceipts(all.stream().filter(item -> CaseFinanceRules.RECEIPT.equals(item.getTransactionType())
                        && isPending(item))
                .map(item -> toTransactionVO(item, context, row)).toList());
        result.setRejectedTransactions(all.stream().filter(item -> CaseFinanceRules.REJECTED.equals(item.getApprovalStatus())
                        || CaseFinanceRules.REJECTED.equals(item.getTransactionStatus()))
                .map(item -> toTransactionVO(item, context, row)).toList());
        var invoiceDetails = invoiceService.list(row.getId(), context);
        if (!limited) {
            Map<String, BigDecimal> allocatedByInvoice = new java.util.HashMap<>();
            for (CaseFinanceTransaction item : all) {
                if (CaseFinanceRules.RECEIPT.equals(item.getTransactionType()) && occupiesReceiptAmount(item)
                        && StringUtils.hasText(item.getInvoiceId()) && item.getAmount() != null) {
                    allocatedByInvoice.merge(item.getInvoiceId(), item.getAmount(), BigDecimal::add);
                }
            }
            invoiceDetails.forEach(invoice -> invoice.setAllocatedReceiptAmount(
                    allocatedByInvoice.getOrDefault(invoice.getId(), BigDecimal.ZERO)));
        }
        result.setInvoices(invoiceDetails);
        boolean canSubmitReceipt = canSubmit(row, context);
        boolean canSubmitAdjustment = canSubmitReceipt || canSubmitAdjustment(row, context);
        result.setCanSubmitReceipt(canSubmitReceipt);
        result.setCanSubmitTransaction(canSubmitReceipt || canSubmitAdjustment);
        result.setCanSubmitAdjustment(canSubmitAdjustment);
        boolean canReview = !limited && !CaseRules.CANCELED.equals(row.getCaseStatus())
                && !CaseRules.isReadOnlyCaseStatus(row.getCaseStatus()) && reviewAccess.isFinanceManager(context);
        result.setCanConfirmReceipt(canReview);
        result.setCanReviewTransaction(canReview);
        result.setCanCompleteTransaction(canReview);
        result.setCanCompleteReservePayment(canReview);
        return result;
    }

    /** 协办律师、律师助理和业务员只接收本人发票分配信息，不返回案件汇总或财务流水。 */
    private boolean isLimitedFinanceViewer(CaseRecord row, RequestContext context) {
        if (reviewAccess.isFinanceManager(context)) return false;
        long leadCount = members.selectCount(new LambdaQueryWrapper<CaseUserRelation>()
                .eq(CaseUserRelation::getTenantId, context.getTenantId())
                .eq(CaseUserRelation::getCaseId, row.getId())
                .eq(CaseUserRelation::getUserId, context.getUserId())
                .eq(CaseUserRelation::getDeleteFlag, 0)
                .eq(CaseUserRelation::getRelationType, CaseRules.LEAD));
        return leadCount == 0;
    }

    private boolean canSubmit(CaseRecord row, RequestContext context) {
        if (!CaseFinanceRules.SUBMIT_STATUSES.contains(row.getCaseStatus())) return false;
        try {
            requireCanSubmit(row, context, CaseFinanceRules.RECEIPT);
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private boolean canSubmitAdjustment(CaseRecord row, RequestContext context) {
        return CaseFinanceRules.SUBMIT_STATUSES.contains(row.getCaseStatus()) && reviewAccess.isFinanceManager(context);
    }

    private CaseFinanceSummaryVO toSummaryVO(CaseFinanceSummary summary, CaseRecord row) {
        CaseFinanceSummaryVO result = new CaseFinanceSummaryVO();
        result.setCaseId(row.getId());
        if (summary != null) {
            result.setId(summary.getId());
            result.setFeeMethod(summary.getFeeMethod());
            result.setCumulativeReceivable(summary.getCumulativeReceivable());
            result.setCumulativeInvoiced(summary.getCumulativeInvoiced());
            result.setCumulativeReceived(summary.getCumulativeReceived());
            result.setCumulativeRefunded(summary.getCumulativeRefunded());
            result.setActualReceived(summary.getActualReceived());
            result.setPayableReserve(summary.getPayableReserve());
            result.setPaidReserve(summary.getPaidReserve());
            result.setSupplement(summary.getSupplement());
            result.setSummaryVersion(summary.getSummaryVersion());
            result.setCalculatedAt(summary.getCalculatedAt());
            result.setCreateBy(summary.getCreateBy());
            result.setCreateTime(summary.getCreateTime());
            result.setUpdateBy(summary.getUpdateBy());
            result.setUpdateTime(summary.getUpdateTime());
        } else {
            CaseIntakeFee fee = intakeFees.selectOne(new LambdaQueryWrapper<CaseIntakeFee>()
                    .eq(CaseIntakeFee::getTenantId, row.getTenantId())
                    .eq(CaseIntakeFee::getCaseId, row.getId())
                    .eq(CaseIntakeFee::getDeleteFlag, 0));
            result.setFeeMethod(fee == null ? null : fee.getFeeMethod());
            result.setCumulativeReceivable(fee == null ? BigDecimal.ZERO
                    : firstNonNull(fee.getCumulativeReceivable(), fee.getTargetAmount()));
            result.setCumulativeInvoiced(BigDecimal.ZERO);
            result.setCumulativeReceived(BigDecimal.ZERO);
            result.setCumulativeRefunded(BigDecimal.ZERO);
            result.setActualReceived(BigDecimal.ZERO);
            result.setPayableReserve(BigDecimal.ZERO);
            result.setPaidReserve(BigDecimal.ZERO);
            result.setSupplement(fee == null ? null : fee.getSupplement());
            result.setSummaryVersion(0L);
        }
        return result;
    }

    private CaseFinanceTransactionVO toTransactionVO(CaseFinanceTransaction item, RequestContext context, CaseRecord row) {
        CaseFinanceTransactionVO result = new CaseFinanceTransactionVO();
        result.setId(item.getId());
        result.setCaseId(item.getCaseId());
        result.setInvoiceId(item.getInvoiceId());
        result.setAllocationId(item.getAllocationId());
        result.setTransactionType(item.getTransactionType());
        result.setTransactionStatus(item.getTransactionStatus());
        result.setApprovalStatus(item.getApprovalStatus());
        result.setSettlementStatus(item.getSettlementStatus());
        result.setReviewerUserId(item.getReviewerUserId());
        result.setReviewerName(item.getReviewerName());
        result.setApprovalReference(item.getApprovalReference());
        result.setRefundReason(item.getRefundReason());
        result.setVoidAmount(item.getVoidAmount());
        result.setReserveAmount(item.getReserveAmount());
        result.setReviewComment(item.getReviewComment());
        result.setFeeType(item.getFeeType());
        result.setConfirmedBy(item.getConfirmedBy());
        result.setConfirmedName(item.getConfirmedName());
        result.setConfirmedAt(item.getConfirmedAt());
        result.setSubmittedAt(item.getCreateTime());
        result.setCounterpartyName(item.getCounterpartyName());
        result.setAccountNumberSnapshot(reviewAccess.isFinanceManager(context)
                ? item.getAccountNumberSnapshot() : maskAccountNumber(item.getAccountNumberSnapshot()));
        result.setBankName(item.getBankName());
        result.setAmount(item.getAmount());
        result.setOccurredAt(item.getOccurredAt());
        result.setReviewedAt(item.getReviewedAt());
        result.setPaymentMethod(item.getPaymentMethod());
        result.setInvoiceStatus(resolveInvoiceStatus(item.getTransactionType(), item.getInvoiceStatus(), item.getInvoiceId()));
        result.setReserveFlag(item.getReserveFlag());
        result.setApplicantUserId(item.getApplicantUserId());
        result.setApplicantName(item.getApplicantName());
        result.setIdempotencyKey(item.getIdempotencyKey());
        result.setRemark(item.getRemark());
        result.setCreateBy(item.getCreateBy());
        result.setCreateTime(item.getCreateTime());
        result.setUpdateBy(item.getUpdateBy());
        result.setUpdateTime(item.getUpdateTime());
        boolean editableCase = !CaseRules.CANCELED.equals(row.getCaseStatus())
                && !CaseRules.isReadOnlyCaseStatus(row.getCaseStatus());
        boolean financeManager = reviewAccess.isFinanceManager(context);
        boolean canModify = financeManager && editableCase && !isInvoiced(item)
                && !CaseFinanceRules.RESERVE_PAYMENT.equals(item.getTransactionType());
        result.setCanEdit(canModify);
        result.setCanDelete(canModify);
        result.setCanReview(financeManager && editableCase && isPending(item));
        return result;
    }

    /** 银行账号仅向当前租户财务主管完整展示，其余案件可见人员只显示尾号。 */
    private String maskAccountNumber(String accountNumber) {
        if (!StringUtils.hasText(accountNumber)) return accountNumber;
        String normalized = accountNumber.replaceAll("\\s", "");
        if (normalized.length() <= 4) return "****";
        return "*".repeat(normalized.length() - 4) + normalized.substring(normalized.length() - 4);
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
