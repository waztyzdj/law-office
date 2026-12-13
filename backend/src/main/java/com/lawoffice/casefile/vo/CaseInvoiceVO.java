package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.BaseVO;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
public class CaseInvoiceVO extends BaseVO {
    private String caseId;
    private String caseNo;
    private String caseTitle;
    private String invoiceTitle;
    private String invoiceNumber;
    private String invoiceType;
    private String ticketType;
    private String collectionMethod;
    private String serviceItem;
    private String partyId;
    private String identityNumber;
    private Boolean generalTaxpayer;
    private String contactAddress;
    private String contactPhone;
    private Integer quantity;
    private String unit;
    private String specification;
    private Boolean paid;
    private String payer;
    private java.time.LocalDate paidAt;
    private String email;
    private String contractId;
    private String pickupLocation;
    private String recipientName;
    private String recipientPhone;
    private String province;
    private String city;
    private String district;
    private String detailAddress;
    private String postalCode;
    private String financeRemark;
    private String invoiceStatus;
    private Long revision;
    private String reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    private String reviewComment;
    private Boolean canReview;
    private Boolean canEditIssueInfo;
    private Boolean canConfirmAllocation;
    private Boolean canResubmitAllocation;
    private Boolean canRegisterPayment;
    private List<String> receiptIds;
    private BigDecimal retentionRatio;
    private BigDecimal invoiceAmount;
    private String allocationMode;
    private BigDecimal receivableAmount;
    private BigDecimal receivedAmount;
    /** 完整财务详情中已被收费占用的票额，含待审收费，按退款前原额计算。 */
    private BigDecimal allocatedReceiptAmount;
    private LocalDateTime appliedAt;
    private LocalDateTime issuedAt;
    private LocalDateTime voidedAt;
    private String applicantUserId;
    private String applicantName;
    private String fileRelationId;
    private String invoiceFileName;
    private String invoiceFileNo;
    private Boolean canDownload;
    private String remark;
    private List<CaseInvoiceAllocationVO> allocations;
}
