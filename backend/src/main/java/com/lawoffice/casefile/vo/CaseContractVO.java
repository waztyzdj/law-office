package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class CaseContractVO extends BaseVO {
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
