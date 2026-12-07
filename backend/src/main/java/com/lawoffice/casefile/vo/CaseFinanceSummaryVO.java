package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class CaseFinanceSummaryVO extends BaseVO {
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
