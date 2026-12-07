package com.lawoffice.casefile.vo;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
import java.util.List;

@Getter @Setter
public class CaseContractApplicationVO {
    private String id;
    private String caseId;
    private String caseTitle;
    private String contractId;
    private String fileName;
    private Integer copies;
    private String deliveryMethod;
    private String pickupLocation;
    private String recipientName;
    private String recipientPhone;
    private String recipientAddress;
    private String remark;
    private String applicantName;
    private LocalDateTime appliedAt;
    private String applicationStatus;
    private Long revision;
    private String reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    private String reviewComment;
    private boolean canReview;
    private boolean canDownload;

    @Getter @Setter
    public static class Options {
        private String caseId;
        private String caseTitle;
        private Long revision;
        private String pickupLocation;
        private List<Template> templates;
        private List<CaseInvoiceAddressVO> addresses;
        private List<CaseContractApplicationVO> applications;
        private boolean canApply;
    }

    public record Template(String id, String name, String contractType) {}
}
