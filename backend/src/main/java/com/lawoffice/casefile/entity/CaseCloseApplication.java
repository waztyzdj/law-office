package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("case_close_application")
public class CaseCloseApplication extends BaseTenantEntity {
    private String caseId;
    private String stageInstanceId;
    private String applicationNo;
    private String closeStatus;
    private String applicantUserId;
    private String applicantName;
    private LocalDateTime submittedAt;
    private String riskReviewerUserId;
    private String riskReviewerName;
    private LocalDateTime riskReviewedAt;
    private String riskComment;
    private String financeReviewerUserId;
    private String financeReviewerName;
    private LocalDateTime financeReviewedAt;
    private String financeComment;
    private LocalDateTime closedAt;
    private Long revision;
}
