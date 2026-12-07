package com.lawoffice.casefile.req;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

public final class CaseContractRequest {
    private CaseContractRequest() {}

    @Getter @Setter
    public static class Upload {
        @NotBlank @Size(max=64)
        private String caseId;
        @NotNull @PositiveOrZero
        private Long revision;
        @NotBlank @Size(max=24)
        private String contractType;
    }

    public record Approve(@NotBlank @Size(max=64) String caseId,
                          @NotNull @PositiveOrZero Long revision,
                          @Size(max=2000) String comment) {}

    public record Reject(@NotBlank @Size(max=64) String caseId,
                         @NotNull @PositiveOrZero Long revision,
                         @NotBlank @Size(max=2000) String comment) {}

    public record Submit(@NotBlank @Size(max=64) String caseId,
                         @NotNull @PositiveOrZero Long revision) {}
}
