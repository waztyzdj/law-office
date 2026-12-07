package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
@TableName("case_intake_fee")
public class CaseIntakeFee extends BaseTenantEntity {
    private String caseId;
    private String feeMethod;
    private BigDecimal targetAmount;
    private BigDecimal cumulativeReceivable;
    private String supplement;
}
