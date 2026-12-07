package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("case_record")
public class CaseRecord extends BaseTenantEntity {
    private String caseNo;
    private String caseSerialNo;
    private String caseTitle;
    private String caseType;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String bidStatus;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Boolean internalProject;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String causeId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String causeNameSnapshot;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String causeCategorySnapshot;
    private String projectTypeId;
    private String projectTypeNameSnapshot;
    private String projectName;
    private String sourceType;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String sourceDepartId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String sourceDepartName;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String marketDepartId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String marketDepartName;
    private String criminalType;
    private String caseStatus;
    private String currentStage;
    private java.time.LocalDate receiveDate;
    private java.time.LocalDate closeDate;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
    private String lawyerInsight;
    private Long revision;
}
