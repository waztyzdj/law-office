package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("case_finance_summary")
public class CaseFinanceSummary extends BaseTenantEntity {
    private String caseId;
    private String feeMethod;
    private BigDecimal cumulativeReceivable;
    private BigDecimal cumulativeInvoiced;
    private BigDecimal cumulativeReceived;
    private BigDecimal cumulativeRefunded;
    private BigDecimal actualReceived;
    private BigDecimal payableReserve;
    private BigDecimal paidReserve;
    private String supplement;
    private Long summaryVersion;
    private LocalDateTime calculatedAt;
}
