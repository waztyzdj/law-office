package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
public class CaseIntakeFeeVO extends BaseVO {
    private String caseId;
    private String feeMethod;
    private BigDecimal targetAmount;
    private BigDecimal cumulativeReceivable;
    private String supplement;
}
