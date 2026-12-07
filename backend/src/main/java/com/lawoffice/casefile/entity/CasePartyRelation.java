package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("case_party_relation")
public class CasePartyRelation extends BaseTenantEntity {
    private String caseId;
    private String partyId;
    private String relationType;
    private String relationNameSnapshot;
    private Integer sortOrder;
    private String remark;
}
