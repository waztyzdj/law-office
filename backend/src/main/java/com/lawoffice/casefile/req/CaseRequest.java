package com.lawoffice.casefile.req;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.time.LocalDate;
import lombok.Data;
import lombok.NoArgsConstructor;
import static com.lawoffice.casefile.constant.CaseRules.MAX_MEMBERS;

/** 案件业务接口入参，租户、案件状态和快照均由服务端确定。 */
public final class CaseRequest {
    private CaseRequest() {}

    public record Id(@NotBlank @Size(max=64) String id) {}
    public record Change(@NotBlank @Size(max=64) String id, @NotNull @PositiveOrZero Long revision) {}
    @Data @NoArgsConstructor
    public static class Page {
        @Min(1) private int pageNum=1;
        @Min(1) @Max(100) private int pageSize=20;
        @Size(max=200) private String keyword;
        @Size(max=32) private String caseType;
        @Size(max=24) private String caseStatus;
        @Pattern(regexp="intake|contract|closing|archive") private String currentStage;
        @Pattern(regexp="all|mine|lead_lawyer|co_lawyer|legal_assistant|business_manager|public|history") private String scope;
        @Pattern(regexp="personal|public") private String sourceType;
        @Pattern(regexp="created|updated|receivable|received") private String sortBy;
        private Boolean ascending;
        @Size(max=200) private String caseNo;
        @Size(max=200) private String caseSerialNo;
        @Size(max=200) private String caseTitle;
        @Size(max=200) private String entrustingName;
        @Size(max=200) private String opponentName;
        @Size(max=200) private String interestedPartyName;
        @Size(max=200) private String criminalSuspectName;
        @Size(max=2000) private String caseDescription;
        @Size(max=500) private String overseasCountries;
        @Size(max=2) private List<@NotNull @Pattern(regexp="personal|public") String> sourceTypes;
        @Size(max=30) private List<@NotBlank @Size(max=24) String> caseStatuses;
        @Size(max=100) private List<@NotBlank @Size(max=64) String> leadLawyerIds;
        @Size(max=100) private List<@NotBlank @Size(max=64) String> coLawyerIds;
        @Size(max=100) private List<@NotBlank @Size(max=64) String> legalAssistantIds;
        @Pattern(regexp="one_time|annual|installment|hourly|per_item|risk_agency|semi_risk_agency|other") private String feeMethod;
        private Boolean legalAid;
        @Pattern(regexp="won|bidding|lost") private String bidStatus;
        private Boolean internalProject;
        private LocalDate receivedFrom,receivedTo,reviewedFrom,reviewedTo,
                closureAppliedFrom,closureAppliedTo,closureApprovedFrom,closureApprovedTo,
                contractEffectiveFrom,contractEffectiveTo;

        /** 兼容已有列表调用及集成测试；新增筛选通过命名字段提交。 */
        public Page(int pageNum,int pageSize,String keyword,String caseType,String caseStatus,String scope,
                    String sourceType,String sortBy,Boolean ascending) {
            this.pageNum=pageNum;this.pageSize=pageSize;this.keyword=keyword;this.caseType=caseType;
            this.caseStatus=caseStatus;this.scope=scope;this.sourceType=sourceType;this.sortBy=sortBy;this.ascending=ascending;
        }
    }
    public record Member(@NotBlank @Size(max=64) String userId, @NotBlank @Size(max=32) String relationType) {}
    public record Party(@Size(max=64) String id, @NotBlank @Size(max=32) String relationType, @NotBlank @Size(max=32) String partyType,
                        @NotBlank @Size(max=200) String partyName, @Size(max=32) String idType,
                        @Size(max=256) String idNo, @Size(max=64) String unifiedSocialCreditCode) {}
    public record Members(@NotBlank @Size(max=64) String id, @NotNull @PositiveOrZero Long revision,
                          @NotEmpty @Size(max=MAX_MEMBERS) List<@NotNull @Valid Member> members) {}
    public record Draft(@Size(max=64) String id, @PositiveOrZero Long revision, @NotBlank @Size(max=32) String caseType,
                        @Size(max=200) String caseTitle, @NotBlank @Size(max=16) String sourceType,
                        @Size(max=64) String sourceDepartId, @Size(max=64) String marketDepartId, @Size(max=64) String causeId, @Size(max=40) String criminalType,
                        @Size(max=64) String projectTypeId, @Size(max=30) String projectName, @Size(max=1000) String remark,
                        @NotNull @Size(max=MAX_MEMBERS) List<@NotNull @Valid Member> members,
                        @NotNull @Size(max=1000) List<@NotNull @Valid Party> parties,
                        @Pattern(regexp="won|bidding|lost") String bidStatus,Boolean internalProject) {
        public Draft(String id,Long revision,String caseType,String caseTitle,String sourceType,
                     String sourceDepartId,String marketDepartId,String causeId,String criminalType,
                     String projectTypeId,String projectName,String remark,List<Member> members,List<Party> parties) {
            this(id,revision,caseType,caseTitle,sourceType,sourceDepartId,marketDepartId,causeId,criminalType,
                    projectTypeId,projectName,remark,members,parties,null,null);
        }
    }
    public record Cause(@Size(max=64) String id, @Size(max=64) String parentId, @NotBlank @Size(max=64) String causeCode,
                        @NotBlank @Size(max=200) String causeName, @NotBlank @Size(max=32) String causeCategory,
                        @NotBlank @Size(max=16) String status, @Min(0) int sortOrder) {}
}
