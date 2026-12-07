package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("case_party")
public class CaseParty extends BaseTenantEntity {
    private String caseId;
    private String partyType;
    private String partyName;
    private String idType;
    @TableField(select = false)
    private String idNo;
    @TableField(select = false)
    private String unifiedSocialCreditCode;
}
