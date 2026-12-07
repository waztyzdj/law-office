package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("case_archive_record")
public class CaseArchiveRecord extends BaseTenantEntity {
    private String caseId;
    private String stageInstanceId;
    private String archiveNo;
    private String archiveStatus;
    private String submitterUserId;
    private String submitterName;
    private LocalDateTime submittedAt;
    private String reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    private String reviewComment;
    private LocalDateTime archivedAt;
    private Long revision;
}
