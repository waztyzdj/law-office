package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CaseUserRelationVO extends BaseVO {
    private String caseId;
    private String userId;
    private String usernameSnapshot;
    private String userNameSnapshot;
    private String relationType;
    private Integer sortOrder;
}
