package com.lawoffice.casefile.req;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 案件收费、退款、退票和退票退费记录请求。 */
public final class CaseFinanceRequest {
    private CaseFinanceRequest() {}

    public record SubmitTransaction(
            @NotBlank @Size(max=64) String caseId,
            @NotNull @PositiveOrZero Long revision,
            @NotBlank @Pattern(regexp="receipt|refund|invoice_void|invoice_refund") String transactionType,
            @NotNull @DecimalMin(value="0.00") @Digits(integer=13,fraction=2) BigDecimal amount,
            @Size(max=32) String feeType,
            @Size(max=200) String counterpartyName,
            @Size(max=128) String accountNumberSnapshot,
            @Size(max=200) String bankName,
            LocalDateTime occurredAt,
            @Size(max=32) String paymentMethod,
            @Size(max=24) String invoiceStatus,
            @Size(max=64) String invoiceId,
            @DecimalMin(value="0.00") @Digits(integer=13,fraction=2) BigDecimal voidAmount,
            @Min(0) @Max(1) Integer reserveFlag,
            @DecimalMin(value="0.00") @Digits(integer=13,fraction=2) BigDecimal reserveAmount,
            @Size(max=100) String approvalReference,
            @Size(max=1000) String refundReason,
            @NotBlank @Size(max=100) String idempotencyKey,
            @Size(max=1000) String remark) {}

    /** 财务主管更正已保存的案件收支明细。 */
    public record UpdateTransaction(
            @NotBlank @Size(max=64) String caseId,
            @NotNull @PositiveOrZero Long revision,
            @NotBlank @Size(max=64) String transactionId,
            @NotNull @DecimalMin(value="0.00") @Digits(integer=13,fraction=2) BigDecimal amount,
            @Size(max=32) String feeType,
            @Size(max=200) String counterpartyName,
            @Size(max=128) String accountNumberSnapshot,
            @Size(max=200) String bankName,
            LocalDateTime occurredAt,
            @Size(max=32) String paymentMethod,
            @Size(max=24) String invoiceStatus,
            @Size(max=64) String invoiceId,
            @DecimalMin(value="0.00") @Digits(integer=13,fraction=2) BigDecimal voidAmount,
            @Min(0) @Max(1) Integer reserveFlag,
            @DecimalMin(value="0.00") @Digits(integer=13,fraction=2) BigDecimal reserveAmount,
            @Size(max=100) String approvalReference,
            @Size(max=1000) String refundReason,
            @Size(max=1000) String remark) {}

    /** 当前租户财务主管删除案件收支明细。 */
    public record DeleteTransaction(@NotBlank @Size(max=64) String caseId,
                                    @NotNull @PositiveOrZero Long revision,
                                    @NotBlank @Size(max=64) String transactionId) {}

    public record ReviewTransaction(
            @NotBlank @Size(max=64) String caseId,
            @NotNull @PositiveOrZero Long revision,
            @NotBlank @Size(max=64) String transactionId,
            @NotBlank @Pattern(regexp="approve|reject") String result,
            @Size(max=2000) String comment) {}

    public record CompleteTransaction(
            @NotBlank @Size(max=64) String caseId,
            @NotNull @PositiveOrZero Long revision,
            @NotBlank @Size(max=64) String transactionId,
            @NotNull LocalDateTime occurredAt) {}

    /** 财务主管登记向发票分配人支付款项，省略预留款标志兼容旧版预留款登记。 */
    public record CompleteReservePayment(
            @NotBlank @Size(max=64) String caseId,
            @NotNull @PositiveOrZero Long revision,
            @NotBlank @Size(max=64) String allocationId,
            @NotNull @DecimalMin(value="0.01") @Digits(integer=13,fraction=2) BigDecimal amount,
            @NotNull LocalDateTime occurredAt,
            @Size(max=1000) String remark,
            Boolean reserveFlag,
            @Size(max=100) String idempotencyKey) {
        public CompleteReservePayment(String caseId, Long revision, String allocationId, BigDecimal amount,
                                      LocalDateTime occurredAt, String remark) {
            this(caseId, revision, allocationId, amount, occurredAt, remark, true, null);
        }
    }

    /** 兼容旧版仅支持收款的提交协议。 */
    public record LegacySubmitReceipt(@NotBlank @Size(max=64) String caseId,
                                      @NotNull @PositiveOrZero Long revision,
                                      @NotBlank @Size(max=32) String feeType,
                                      @NotNull @DecimalMin(value="0.01") @Digits(integer=13,fraction=2) BigDecimal amount,
                                      @NotBlank @Size(max=100) String idempotencyKey,
                                      @Size(max=1000) String remark) {}

    /** 兼容旧版确认收款请求，提交即表示财务主管确认到账。 */
    public record LegacyConfirmReceipt(@NotBlank @Size(max=64) String caseId,
                                       @NotNull @PositiveOrZero Long revision,
                                       @NotBlank @Size(max=64) String transactionId) {}

    /** 兼容既有收款提交调用方。 */
    public record SubmitReceipt(@NotBlank @Size(max=64) String caseId,
                                @NotNull @PositiveOrZero Long revision,
                                @NotBlank @Pattern(regexp="receipt|refund|invoice_void|invoice_refund") String transactionType,
                                @NotNull @DecimalMin("0.00") @Digits(integer=13,fraction=2) BigDecimal amount,
                                @Size(max=32) String feeType,
                                @Size(max=200) String counterpartyName,
                                @Size(max=128) String accountNumberSnapshot,
                                @Size(max=200) String bankName,
                                LocalDateTime occurredAt,
                                @Size(max=32) String paymentMethod,
                                @Size(max=24) String invoiceStatus,
                                @Size(max=64) String invoiceId,
                                @DecimalMin("0.00") @Digits(integer=13,fraction=2) BigDecimal voidAmount,
                                @DecimalMin("0.00") @Digits(integer=13,fraction=2) BigDecimal reserveAmount,
                                @Size(max=100) String approvalReference,
                                @Size(max=1000) String refundReason,
                                @NotBlank @Size(max=100) String idempotencyKey,
                                @Size(max=1000) String remark) {}

    /** 兼容既有确认收款调用方。 */
    public record ConfirmReceipt(@NotBlank @Size(max=64) String caseId,
                                 @NotNull @PositiveOrZero Long revision,
                                 @NotBlank @Size(max=64) String transactionId,
                                 @NotBlank @Pattern(regexp="approve|reject") String result,
                                 @Size(max=2000) String comment) {}
}
