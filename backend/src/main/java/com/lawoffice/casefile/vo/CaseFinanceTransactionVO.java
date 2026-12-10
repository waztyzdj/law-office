package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class CaseFinanceTransactionVO extends BaseVO {
    private String caseId;
    private String invoiceId;
    private String allocationId;
    private String transactionType;
    private String transactionStatus;
    private String approvalStatus;
    private String settlementStatus;
    private String reviewerUserId;
    private String reviewerName;
    private String approvalReference;
    private String refundReason;
    private BigDecimal voidAmount;
    private BigDecimal reserveAmount;
    private String reviewComment;
    private String feeType;
    private String confirmedBy;
    private String confirmedName;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern="yyyy-MM-dd HH:mm:ss",timezone="GMT+8")
    private LocalDateTime confirmedAt;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern="yyyy-MM-dd HH:mm:ss",timezone="GMT+8")
    private LocalDateTime submittedAt;
    private String counterpartyName;
    private String accountNumberSnapshot;
    private String bankName;
    private BigDecimal amount;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern="yyyy-MM-dd HH:mm:ss",timezone="GMT+8")
    private LocalDateTime occurredAt;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern="yyyy-MM-dd HH:mm:ss",timezone="GMT+8")
    private LocalDateTime reviewedAt;
    private String paymentMethod;
    private String invoiceStatus;
    private Integer reserveFlag;
    private String applicantUserId;
    private String applicantName;
    private String idempotencyKey;
    private String remark;
    private boolean canEdit;
    private boolean canDelete;
    private boolean canReview;
}
