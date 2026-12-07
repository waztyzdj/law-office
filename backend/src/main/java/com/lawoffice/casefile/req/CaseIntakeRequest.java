package com.lawoffice.casefile.req;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

/** 收案业务接口入参。案件状态、租户和委托人名称由服务端校验与生成。 */
public final class CaseIntakeRequest {
    private CaseIntakeRequest() {}

    public record Id(@NotBlank @Size(max=64) String id) {}

    public record Save(@NotBlank @Size(max=64) String caseId, @NotNull @PositiveOrZero Long revision,
                       @NotNull @Valid CaseInfo caseInfo, @NotNull @Valid ClientInfo clientInfo,
                       @NotNull @Valid FeeInfo feeInfo) {}

    public record CaseInfo(@NotEmpty @Size(max=20) List<@NotBlank @Size(max=40) String> litigationStages,
                           Boolean legalAid, @NotNull Boolean overseasLegalService,
                           @NotBlank @Size(max=200) String courtName,
                           @NotBlank @Size(max=2000) String caseDescription,
                           @Size(max=500) String overseasCountries) {
        public CaseInfo(List<String> litigationStages,Boolean legalAid,Boolean overseasLegalService,String courtName,String caseDescription) {
            this(litigationStages,legalAid,overseasLegalService,courtName,caseDescription,null);
        }
    }

    public record ClientInfo(@NotBlank @Size(max=64) String clientPartyId,
                             @NotBlank @Size(max=40) @Pattern(regexp="[+()\\d\\s-]{6,40}",message="联系电话格式无效") String phone,
                             @Email @Size(max=254) String email,
                             @Size(max=500) String address) {}

    public record FeeInfo(@NotBlank @Size(max=32) @Pattern(regexp="one_time|annual|installment|hourly|per_item|risk_agency|semi_risk_agency|other") String feeMethod,
                          @NotNull @DecimalMin("0.00") @Digits(integer=13,fraction=2) BigDecimal targetAmount,
                          @NotNull @DecimalMin("0.00") @Digits(integer=13,fraction=2) BigDecimal cumulativeReceivable,
                          @Size(max=1000) String supplement) {}
}
