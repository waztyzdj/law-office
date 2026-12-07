package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("case_intake_info")
public class CaseIntakeInfo extends BaseTenantEntity {
    private String caseId;
    private String litigationStagesJson;
    private Boolean legalAid;
    private Boolean overseasLegalService;
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String overseasCountries;
    private String courtName;
    private String caseDescription;
}
