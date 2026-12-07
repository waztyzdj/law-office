package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter @Setter
@TableName("case_contract_application")
public class CaseContractApplication extends BaseTenantEntity {
    private String caseId;
    private String contractId;
    private String contractType;
    private String templateName;
    private Integer copies;
    private String remark;
    private String deliveryMethod;
    private String pickupLocation;
    private String recipientName;
    private String recipientPhone;
    private String recipientAddress;
    private String applicantUserId;
    private String applicantName;
    private LocalDateTime appliedAt;
    private String applicationStatus;
    private Long revision;
    private String reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    private String reviewComment;
}
