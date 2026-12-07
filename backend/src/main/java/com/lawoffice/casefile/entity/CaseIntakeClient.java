package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("case_intake_client")
public class CaseIntakeClient extends BaseTenantEntity {
    private String caseId;
    private String clientPartyId;
    private String clientNameSnapshot;
    private String phone;
    private String email;
    private String address;
}
