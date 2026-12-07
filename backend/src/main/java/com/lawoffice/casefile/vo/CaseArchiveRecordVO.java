package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class CaseArchiveRecordVO extends BaseVO {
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
