package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class CaseCloseApplicationVO extends BaseVO {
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
