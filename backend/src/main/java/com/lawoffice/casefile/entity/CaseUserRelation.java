package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("case_user_relation")
public class CaseUserRelation extends BaseTenantEntity {
    private String caseId;
    private String userId;
    private String usernameSnapshot;
    private String userNameSnapshot;
    private String relationType;
    private Integer sortOrder;
}
