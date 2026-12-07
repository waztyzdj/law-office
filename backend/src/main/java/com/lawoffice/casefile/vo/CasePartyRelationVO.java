package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CasePartyRelationVO extends BaseVO {
    private String caseId;
    private String partyId;
    private String relationType;
    private String relationNameSnapshot;
    private Integer sortOrder;
    private String remark;
}
