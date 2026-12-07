package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class CaseClosureMaterialVO extends BaseVO {
    private String caseId;
    private String stageInstanceId;
    private String materialType;
    private String materialName;
    private String fileRelationId;
    private Integer requiredFlag;
    private String materialStatus;
    private String uploadedBy;
    private LocalDateTime uploadedAt;
    private String reviewComment;
}
