package com.lawoffice.casefile.req;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.util.List;

/** 函件申请及风控审核入参，用户、租户与审核人信息均由服务端上下文确定。 */
public final class CaseLetterRequest {
    private CaseLetterRequest() {}

    public record ListQuery(@NotBlank @Size(max=64) String caseId) {}

    public record Apply(@NotBlank @Size(max=64) String caseId,
                        @NotNull @PositiveOrZero Long revision,
                        @NotBlank @Size(max=32) String letterType,
                        @NotBlank @Size(max=200) String letterTitle,
                        @Size(max=200) String recipientName,
                        @Size(max=1000) String remark) {}

    /** 一次提交同案多封函件，案件版本只递增一次，各函件独立审核。 */
    public record ApplyBatch(@NotBlank @Size(max=64) String caseId,
                             @NotNull @PositiveOrZero Long revision,
                             @NotEmpty @Size(max=50) List<@NotNull @Valid Item> letters) {}

    public record Item(@NotBlank @Size(max=32) String letterType,
                       @Size(max=200) String letterTitle,
                       @NotNull @Valid Content content,
                       @NotNull @Min(1) @Max(9999) Integer copies,
                       @NotBlank @Pattern(regexp="pickup|express") String deliveryMethod,
                       @Size(max=500) String pickupLocation,
                       @Size(max=100) String deliveryRecipientName,
                       @Size(max=30) String deliveryRecipientPhone,
                       @Size(max=500) String deliveryRecipientAddress,
                       @Size(max=1000) String remark) {}

    /** 不同函件共用内容协议，服务端按类型只保留适用字段，数据库使用同表独立列。 */
    @Getter @Setter
    public static class Content {
        @Size(max=200) private String clientName;
        @Size(max=200) private String lawFirmName;
        @Size(max=200) private String lawyerName;
        @Size(max=500) private String cause;
        @Size(max=200) private String appellant;
        @Size(max=200) private String defendantName;
        @Size(max=20) private String agencyItem;
        @Size(max=1000) private String agencyAuthority;
        @Size(max=32) private String caseStage;
        @Size(max=200) private String recipientOrganization;
        @Size(max=1000) private String investigationMatter;
        private LocalDate issueDate;
        private LocalDate validUntil;
        @Size(max=30) private String lawyerPhone;
        @Size(max=10) private String peopleCount;
        @Size(max=1000) private String specificMatter;
        @Size(max=500) private String lawyerContact;
        @Size(max=1000) private String appraisalMatter;
        @Size(max=1000) private String existingProblem;
        @Size(max=500) private String meetingLocation;
        @Size(max=200) private String partyName;
        @Size(max=2000) private String customContent;
    }

    public record Review(@NotBlank @Size(max=64) String id,
                         @NotNull @PositiveOrZero Long revision,
                         @NotBlank @Pattern(regexp="approve|reject") String result,
                         @Size(max=2000) String comment) {}
}
