package com.lawoffice.casefile.req;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public final class CaseWorkRecordRequest {
    private CaseWorkRecordRequest() {}

    public record Save(@Size(max = 64) String id,
                       @NotBlank @Size(max = 64) String caseId,
                       @NotNull LocalDate workDate,
                       @NotBlank @Size(max = 5000) String content,
                       @PositiveOrZero Long revision,
                       List<@NotBlank @Size(max = 64) String> retainedRelationIds) {}

    public record Delete(@NotBlank @Size(max = 64) String id,
                         @NotNull @PositiveOrZero Long revision) {}
}
