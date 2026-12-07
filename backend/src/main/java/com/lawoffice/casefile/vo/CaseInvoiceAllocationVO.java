package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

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
    private String consentStatus;
    private LocalDateTime consentAt;
    private String consentComment;
    private Boolean canConfirm;
}
