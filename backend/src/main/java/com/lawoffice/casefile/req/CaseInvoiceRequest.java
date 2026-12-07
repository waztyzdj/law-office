package com.lawoffice.casefile.req;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class CaseInvoiceRequest {
    private CaseInvoiceRequest() {}

    public record Review(
            @NotBlank @Size(max=64) String id,
            @NotNull @PositiveOrZero Long revision,
            @NotBlank @Pattern(regexp="approve|reject") String result,
            @Size(max=2000) String comment,
            @Size(max=100) String invoiceNumber,
            @Pattern(regexp="personal|company") String ticketType,
            LocalDateTime issuedAt) {
        public Review(String id, Long revision, String result, String comment) {
            this(id, revision, result, comment, null, null, null);
        }
    }

    /** 财务主管登记或更正已审核发票的开票信息。 */
    public record IssueInfo(
            @NotBlank @Size(max=64) String id,
            @NotNull @PositiveOrZero Long revision,
            @NotBlank @Size(max=100) String invoiceNumber,
            @NotBlank @Pattern(regexp="personal|company") String ticketType,
            @NotNull LocalDateTime issuedAt) {}

    public record Apply(
            @NotBlank @Size(max=64) String caseId,
            @NotNull @PositiveOrZero Long revision,
            @NotBlank @Size(max=64) String partyId,
            @NotBlank @Size(max=128) String identityNumber,
            @NotNull Boolean generalTaxpayer,
            @NotBlank @Size(max=200) String contactAddress,
            @NotBlank @Size(max=45) String contactPhone,
            @NotNull @DecimalMin("0.01") @Digits(integer=13,fraction=2) BigDecimal amount,
            @NotBlank @Size(max=64) String serviceItem,
            @NotNull @Min(1) @Max(100000) Integer quantity,
            @Size(max=64) String unit,
            @Size(max=128) String specification,
            @NotNull Boolean paid,
            @Size(max=100) String payer,
            LocalDate paidAt,
            @Email @Size(max=100) String email,
            @Size(max=64) String contractId,
            @NotBlank @Pattern(regexp="pickup|courier") String collectionMethod,
            @Size(max=200) String pickupLocation,
            @Size(max=100) String recipientName,
            @Size(max=45) String recipientPhone,
            @Size(max=64) String province,
            @Size(max=64) String city,
            @Size(max=64) String district,
            @Size(max=255) String detailAddress,
            @Size(max=20) String postalCode,
            @Size(max=1000) String remark,
            @Size(max=1000) String financeRemark,
            @NotBlank @Pattern(regexp="ratio|amount") String allocationMode,
            @NotEmpty @Size(max=50) List<@Valid Allocation> allocations) {}

    /** 分配主体必须是当前案件有效成员，比例与金额由服务端按分配模式归一并校验。 */
    public record Allocation(
            @NotBlank @Size(max=64) String subjectId,
            @DecimalMin(value="0.0001") @Digits(integer=3,fraction=4) BigDecimal ratio,
            @DecimalMin(value="0.01") @Digits(integer=13,fraction=2) BigDecimal amount) {}

    public record ConfirmAllocation(
            @NotBlank @Size(max=64) String id,
            @NotBlank @Pattern(regexp="agreed|rejected") String result,
            @Size(max=1000) String comment) {}
}
