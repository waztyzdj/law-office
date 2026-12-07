package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("case_closure_material")
public class CaseClosureMaterial extends BaseTenantEntity {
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
