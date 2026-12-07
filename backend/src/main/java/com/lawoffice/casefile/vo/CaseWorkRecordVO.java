package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import com.lawoffice.system.vo.FileUploadVO;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
public class CaseWorkRecordVO extends BaseVO {
    private String caseId;
    private LocalDate workDate;
    private String content;
    private String creatorUserId;
    private String creatorName;
    private Long revision;
    private List<FileUploadVO> materials;
    private boolean canEdit;
    private boolean canDelete;

    @Getter
    @Setter
    public static class Detail {
        private String caseId;
        private boolean canAdd;
        private List<CaseWorkRecordVO> records;
    }
}
