package com.lawoffice.casefile.req;

import jakarta.validation.constraints.*;

public final class CaseContractApplicationRequest {
    private CaseContractApplicationRequest() {}

    public record ListQuery(@NotBlank @Size(max=64) String caseId) {}

    public record Review(@NotBlank @Size(max=64) String id,
                         @NotNull @PositiveOrZero Long revision,
                         @NotBlank @Pattern(regexp="approve|reject") String result,
                         @Size(max=2000) String comment) {}

    public record Apply(@NotBlank @Size(max=64) String caseId,
                        @NotNull @PositiveOrZero Long revision,
                        @NotBlank @Size(max=64) String contractId,
                        @NotBlank @Pattern(regexp="formal") String contractType,
                        @NotNull @Min(1) @Max(9999) Integer copies,
                        @Size(max=1000) String remark,
                        @NotBlank @Pattern(regexp="pickup|express") String deliveryMethod,
                        @Size(max=100) String recipientName,
                        @Size(max=30) String recipientPhone,
                        @Size(max=500) String recipientAddress) {}
}
