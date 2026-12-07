package com.lawoffice.casefile.vo;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
import java.util.List;

@Getter @Setter
public class CaseContractDetailVO {
    private String caseId;
    private Long revision;
    private List<ContractFile> preliminaryContracts;
    private List<ContractFile> formalContracts;
    private boolean canUploadPreliminary;
    private boolean canSubmit;
    private boolean canUploadFormal;
    private boolean canApprove;
    private boolean canReject;

    @Getter @Setter
    public static class ContractFile {
        private String id;
        private String fileId;
        private String fileNo;
        private String fileName;
        private Long fileSize;
        private String contentType;
        private String applicantName;
        private LocalDateTime appliedAt;
        private String contractStatus;
        private String contractType;
        private Integer contractVersion;
    }
}
