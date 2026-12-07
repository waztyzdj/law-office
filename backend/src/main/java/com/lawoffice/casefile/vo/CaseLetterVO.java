package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import com.lawoffice.casefile.req.CaseLetterRequest.Content;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
public class CaseLetterVO extends BaseVO {
    private String caseId;
    private String caseTitle;
    private String letterType;
    private String letterTitle;
    private String recipientName;
    private Content content;
    private Integer copies;
    private String deliveryMethod;
    private String pickupLocation;
    private String deliveryRecipientName;
    private String deliveryRecipientPhone;
    private String deliveryRecipientAddress;
    private String letterStatus;
    private String applicantUserId;
    private String applicantName;
    private LocalDateTime appliedAt;
    private LocalDateTime completedAt;
    private String fileRelationId;
    private String remark;
    private Long revision;
    private String reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    private String reviewComment;
    private boolean canReview;

    @Getter @Setter
    public static class Options {
        private String caseId;
        private String caseTitle;
        private Long revision;
        private boolean canApply;
        private Content defaults;
        private List<CaseInvoiceAddressVO> addresses;
    }
}
