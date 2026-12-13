package com.lawoffice.casefile.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("case_invoice")
public class CaseInvoice extends BaseTenantEntity {
    private String caseId;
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
    private LocalDate paidAt;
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
    private String receiptIds;
    private BigDecimal retentionRatio;
    private String invoiceStatus;
    private Long revision;
    private String reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    private String reviewComment;
    private BigDecimal invoiceAmount;
    private String allocationMode;
    private LocalDateTime appliedAt;
    private LocalDateTime issuedAt;
    private LocalDateTime voidedAt;
    private String applicantUserId;
    private String applicantName;
    private String fileRelationId;
    private String remark;
}
