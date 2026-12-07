package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter @Setter
@TableName("case_stage_instance")
public class CaseStageInstance extends BaseTenantEntity {
    private String caseId;
    private String stageCode;
    private Integer attemptNo;
    private String stageStatus;
    private String submitterUserId;
    private String submitterName;
    private LocalDateTime submittedAt;
    private String reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    private String reviewComment;
    private String withdrawnBy;
    private LocalDateTime withdrawnAt;
    private Long revision;
}
