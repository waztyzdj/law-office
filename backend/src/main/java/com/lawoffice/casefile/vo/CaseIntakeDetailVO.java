package com.lawoffice.casefile.vo;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
public class CaseIntakeDetailVO {
    private String caseId;
    private String caseNo;
    private String caseStatus;
    private Long revision;
    /** 首次保存收案资料的时间，来源 case_intake_info.create_time。 */
    private LocalDateTime receivedAt;
    private CaseInfo caseInfo;
    private ClientInfo clientInfo;
    private FeeInfo feeInfo;
    private List<EntrustingParty> entrustingParties;

    @Getter @Setter
    public static class CaseInfo {
        private List<String> litigationStages;
        private Boolean legalAid;
        private Boolean overseasLegalService;
        private String overseasCountries;
        private String courtName;
        private String caseDescription;
    }

    @Getter @Setter
    public static class ClientInfo {
        private String clientPartyId;
        private String clientName;
        private String phone;
        private String email;
        private String address;
    }

    @Getter @Setter
    public static class FeeInfo {
        private String feeMethod;
        private BigDecimal targetAmount;
        private BigDecimal cumulativeReceivable;
        private String supplement;
    }

    @Getter @Setter
    public static class EntrustingParty {
        private String id;
        private String name;
    }
}
