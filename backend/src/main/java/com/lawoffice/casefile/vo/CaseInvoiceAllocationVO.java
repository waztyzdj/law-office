package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
public class CaseInvoiceAllocationVO extends BaseVO {
    private String caseId;
    private String invoiceId;
    private String subjectType;
    private String subjectId;
    private String subjectName;
    private String contact;
    private BigDecimal allocationRatio;
    private BigDecimal allocationAmount;
    private BigDecimal payableTotal;
    private BigDecimal reservePayable;
    private BigDecimal reservePaid;
    private BigDecimal paidTotal;
    private BigDecimal remainingRegular;
    private BigDecimal remainingReserve;
    private List<Payment> payments;
    private String consentStatus;
    private LocalDateTime consentAt;
    private String consentComment;
    private Boolean canConfirm;

    public record Payment(String id, BigDecimal amount, boolean reserveFlag, LocalDateTime occurredAt,
                          String remark, String operatorName) {}
}
