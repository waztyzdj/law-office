package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("case_change_record")
public class CaseChangeRecord extends BaseTenantEntity {
    private String caseId;
    private String operationType;
    private String beforeSnapshotJson;
    private String afterSnapshotJson;
    private String operatorUserId;
    private String operatorName;
    private java.time.LocalDateTime operateTime;
    private String remark;
}
