package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@TableName("case_work_record")
public class CaseWorkRecord extends BaseTenantEntity {
    private String caseId;
    private LocalDate workDate;
    private String content;
    private String creatorUserId;
    private String creatorName;
    private String fileRelationIds;
    private Long revision;
}
