package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("case_contract")
public class CaseContract extends BaseTenantEntity {
    private String caseId;
    private String contractNo;
    private String contractName;
    private String contractType;
    private String contractStatus;
    private Integer contractVersion;
    private String counterpartyName;
    private String applicantUserId;
    private String applicantName;
    private LocalDateTime appliedAt;
    private LocalDateTime reviewedAt;
    private String reviewUserId;
    private String reviewComment;
    private LocalDateTime effectiveAt;
    private LocalDateTime terminatedAt;
    private String terminationReason;
    private String fileRelationId;
    private Integer requiredFlag;
}
