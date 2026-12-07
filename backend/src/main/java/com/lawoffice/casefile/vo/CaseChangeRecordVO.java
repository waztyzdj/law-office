package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CaseChangeRecordVO extends BaseVO {
    private String caseId;
    private String operationType;
    private String beforeSnapshotJson;
    private String afterSnapshotJson;
    private String operatorUserId;
    private String operatorName;
    private java.time.LocalDateTime operateTime;
    private String remark;
}
