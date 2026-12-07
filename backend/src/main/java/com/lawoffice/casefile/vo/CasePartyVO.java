package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CasePartyVO extends BaseVO {
    private String caseId;
    private String partyType;
    private String partyName;
    private String idType;
}
