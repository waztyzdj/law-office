package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CaseRecordVO extends BaseVO {
    private String caseNo;
    private String caseSerialNo;
    private String caseTitle;
    private String caseType;
    private String bidStatus;
    private Boolean internalProject;
    private String causeId;
    private String causeNameSnapshot;
    private String causeCategorySnapshot;
    private String projectTypeId;
    private String projectTypeNameSnapshot;
    private String projectName;
    private String sourceType;
    private String sourceDepartId;
    private String sourceDepartName;
    private String marketDepartId;
    private String marketDepartName;
    private String criminalType;
    private String caseStatus;
    private String currentStage;
    private java.time.LocalDate receiveDate;
    private java.time.LocalDate closeDate;
    private String remark;
    private Long revision;
    private String leadLawyerName;
    private String entrustingNames;
    private String opponentNames;
    private String interestedPartyNames;
    private String criminalSuspectNames;
    private String caseDescription;
    private java.time.LocalDateTime receivedAt;
    private java.math.BigDecimal cumulativeReceivable;
    private java.math.BigDecimal cumulativeReceived;
    private java.util.List<CaseLifecycleDetailVO.Stage> stages;
    /** 详情展示的案件所属租户名称，不写入案件主表。 */
    private String tenantName;
    /** 当前租户内可解析的录入人姓名，找不到有效关联时使用原录入账号。 */
    private String creatorName;
}
