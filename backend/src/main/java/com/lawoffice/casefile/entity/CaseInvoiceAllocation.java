package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("case_invoice_allocation")
public class CaseInvoiceAllocation extends BaseTenantEntity {
    private String caseId;
    private String invoiceId;
    private String subjectType;
    private String subjectId;
    private String subjectName;
    private BigDecimal allocationRatio;
    private BigDecimal allocationAmount;
    private BigDecimal payableTotal;
    private BigDecimal reservePayable;
    private BigDecimal reservePaid;
    private String consentStatus;
    private LocalDateTime consentAt;
    private String consentComment;
}
