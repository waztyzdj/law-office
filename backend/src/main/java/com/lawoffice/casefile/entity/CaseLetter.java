package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
import java.time.LocalDate;

@Getter
@Setter
@TableName("case_letter")
public class CaseLetter extends BaseTenantEntity {
    private String caseId;
    private String letterType;
    private String letterTitle;
    private String recipientName;
    private Integer copies;
    private String deliveryMethod;
    private String pickupLocation;
    private String deliveryRecipientName;
    private String deliveryRecipientPhone;
    private String deliveryRecipientAddress;
    private String clientName;
    private String lawFirmName;
    private String lawyerName;
    private String cause;
    private String appellant;
    private String defendantName;
    private String agencyItem;
    private String agencyAuthority;
    private String caseStage;
    private String recipientOrganization;
    private String investigationMatter;
    private LocalDate issueDate;
    private LocalDate validUntil;
    private String lawyerPhone;
    private String peopleCount;
    private String specificMatter;
    private String lawyerContact;
    private String appraisalMatter;
    private String existingProblem;
    private String meetingLocation;
    private String partyName;
    private String customContent;
    private String letterStatus;
    private String applicantUserId;
    private String applicantName;
    private LocalDateTime appliedAt;
    private LocalDateTime completedAt;
    private String fileRelationId;
    private String remark;
    private Long revision;
    private String reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    private String reviewComment;
}
