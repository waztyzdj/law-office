package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("case_cause")
public class CaseCause extends BaseTenantEntity {
    private String parentId;
    private String causeCode;
    private String causeName;
    private String causeCategory;
    private Integer level;
    private Integer sortOrder;
    private String status;
}
