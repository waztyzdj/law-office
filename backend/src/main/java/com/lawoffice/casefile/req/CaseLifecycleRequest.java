package com.lawoffice.casefile.req;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class CaseLifecycleRequest {
    private CaseLifecycleRequest() {}

    public record Id(@NotBlank @Size(max=64) String id) {}

    public record Action(@NotBlank @Size(max=64) String caseId,
                         @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.PositiveOrZero Long revision,
                         @NotBlank @Size(max=40) String actionCode,
                         @Size(max=100) String idempotencyKey,
                         @Size(max=32) String relatedType,
                         @Size(max=64) String relatedId,
                         @Size(max=2000) String remark) {}

    public record Review(@NotBlank @Size(max=64) String caseId,
                         @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.PositiveOrZero Long revision,
                         @NotBlank @Size(max=20) String result,
                         @Size(max=2000) String comment) {}

    public record OpinionSave(@NotBlank @Size(max=64) String caseId,
                              @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.PositiveOrZero Long revision,
                              @NotBlank @Size(max=20) String opinionType,
                              @NotBlank @Size(max=2000) String opinion) {}

    public record InsightSave(@NotBlank @Size(max=64) String caseId,
                              @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.PositiveOrZero Long revision,
                              @jakarta.validation.constraints.NotNull @Size(max=2000) String insight) {}
}
