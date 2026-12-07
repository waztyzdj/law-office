package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CaseIntakeInfoVO extends BaseVO {
    private String caseId;
    private String litigationStagesJson;
    private Boolean legalAid;
    private Boolean overseasLegalService;
    private String overseasCountries;
    private String courtName;
    private String caseDescription;
}
