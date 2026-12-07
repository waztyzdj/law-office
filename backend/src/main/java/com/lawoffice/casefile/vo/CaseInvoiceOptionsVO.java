package com.lawoffice.casefile.vo;

import lombok.Getter;
import lombok.Setter;
import java.util.List;

@Getter @Setter
public class CaseInvoiceOptionsVO {
    private String caseId;
    private String caseTitle;
    private Long revision;
    private List<Party> parties;
    private List<Contract> contracts;
    private List<CaseInvoiceAddressVO> addresses;
    private String currentUserId;
    private List<AllocationMember> allocationMembers;

    @Getter @Setter
    public static class Party {
        private String id;
        private String name;
        private String partyType;
        private String identityNumber;
    }

    public record Contract(String id, String name) {}

    @Getter @Setter
    public static class AllocationMember {
        private String id;
        private String name;
        private String relationType;
        private String contact;
    }
}
