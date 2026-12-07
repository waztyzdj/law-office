package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CaseCauseVO extends BaseVO {
    private String parentId;
    private String causeCode;
    private String causeName;
    private String causeCategory;
    private Integer level;
    private Integer sortOrder;
    private String status;
}
