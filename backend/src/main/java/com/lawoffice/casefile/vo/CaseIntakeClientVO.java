package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CaseIntakeClientVO extends BaseVO {
    private String caseId;
    private String clientPartyId;
    private String clientNameSnapshot;
    private String phone;
    private String email;
    private String address;
}
