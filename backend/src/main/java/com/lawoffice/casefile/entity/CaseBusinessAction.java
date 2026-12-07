package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter @Setter
@TableName("case_business_action")
public class CaseBusinessAction extends BaseTenantEntity {
    private String caseId;
    private String stageInstanceId;
    private String stageCode;
    private String actionCode;
    private String actionStatus;
    private String relatedType;
    private String relatedId;
    private String idempotencyKey;
    private String operatorUserId;
    private String operatorName;
    private LocalDateTime operatedAt;
    private String remark;
}
