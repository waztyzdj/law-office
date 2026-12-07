package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("case_finance_transaction")
public class CaseFinanceTransaction extends BaseTenantEntity {
    private String caseId;
    private String invoiceId;
    private String allocationId;
    private String transactionType;
    private String transactionStatus;
    /** 财务主管审核状态：pending、approved、rejected。交易状态保留用于展示退款/退票结果。 */
    private String approvalStatus;
    private String reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    /** 退款实际状态：pending、completed；收款及退票默认 completed。 */
    private String settlementStatus;
    private String approvalReference;
    private String refundReason;
    private BigDecimal voidAmount;
    private BigDecimal reserveAmount;
    private String reviewComment;
    private String feeType;
    private String confirmedBy;
    private String confirmedName;
    private LocalDateTime confirmedAt;
    private String counterpartyName;
    private String accountNumberSnapshot;
    private String bankName;
    private BigDecimal amount;
    private LocalDateTime occurredAt;
    private String paymentMethod;
    private String invoiceStatus;
    private Integer reserveFlag;
    private String applicantUserId;
    private String applicantName;
    private String idempotencyKey;
    private String remark;
}
