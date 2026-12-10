package com.lawoffice.casefile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.req.CaseRequest.Draft;
import com.lawoffice.casefile.req.CaseRequest.Member;
import com.lawoffice.casefile.req.CaseRequest.Party;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseRelations;
import com.lawoffice.casefile.service.impl.CaseManagementImpl;
import com.lawoffice.framework.dto.RequestContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.Mockito.*;

class CaseDraftMembersTest {
    private final RequestContext context = RequestContext.builder()
            .userId("creator-id").username("creator-account").tenantId("tenant").build();
    private final ICaseAccessService access = mock();
    private final ICaseRelations relations = mock();
    private final JdbcTemplate jdbc = mock();
    private final CaseManagementImpl cases = new CaseManagementImpl(mock(), mock(), mock(), access,
            relations, mock(), new ObjectMapper().findAndRegisterModules(), jdbc, mock(), mock());

    @Test
    void assignsCreatorWhenNoLeadWasProvided() {
        cases.save(draft(null, List.of()), context);

        verify(relations).members(any(), eq(List.of(new Member(context.getUserId(), CaseRules.LEAD))), eq(context));
    }

    @Test
    void ignoresRequestedLeadAndKeepsOtherRolesOnCreation() {
        var coLawyer = new Member("colleague", CaseRules.CO);
        cases.save(draft(null, List.of(new Member("someone-else", CaseRules.LEAD), coLawyer)), context);

        verify(relations).members(any(), eq(List.of(new Member(context.getUserId(), CaseRules.LEAD), coLawyer)), eq(context));
    }

    @Test
    void keepsSubmittedMembersWhenEditingAnExistingDraft() {
        var row = new CaseRecord();
        row.setId("existing");
        row.setCaseType("legal_adviser");
        row.setCaseStatus(CaseRules.DRAFT);
        row.setRevision(1L);
        when(access.require(row.getId(), context, true, 1L)).thenReturn(row);
        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class))).thenReturn(List.of("existing-lead"));
        var members = List.of(new Member("existing-lead", CaseRules.LEAD));

        cases.save(draft(row.getId(), members), context);

        verify(relations).members(row, members, context);
    }

    @Test
    void refusesToReplaceExistingLeadLawyerWhenEditingDraft() {
        var row = new CaseRecord();
        row.setId("existing");
        row.setCaseType("legal_adviser");
        row.setCaseStatus(CaseRules.DRAFT);
        row.setRevision(1L);
        when(access.require(row.getId(), context, true, 1L)).thenReturn(row);
        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class))).thenReturn(List.of("existing-lead"));

        var exception = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> cases.save(draft(row.getId(), List.of(new Member("replacement", CaseRules.LEAD))), context));

        org.junit.jupiter.api.Assertions.assertEquals("主办律师不能修改", exception.getMessage());
        verify(relations, never()).members(any(), anyList(), any());
    }

    private Draft draft(String id, List<Member> members) {
        var parties = List.of(new Party(null, "entrusting", "company", "委托人", null, null, null),
                new Party(null, "relative_opponent", "company", "相对方", null, null, null));
        return new Draft(id, id == null ? null : 1L, "legal_adviser", null, "personal", null, null,
                null, null, null, null, null, members, parties);
    }
}
