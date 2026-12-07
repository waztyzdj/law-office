package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** 案件详情中的风险/财务审核意见。 */
@Getter
@Setter
@TableName("case_opinion")
public class CaseOpinion extends BaseTenantEntity {
    private String caseId;
    private String opinionType;
    private String opinion;
    private String reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
}
