package com.lawoffice.casefile;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.service.impl.CaseAccessServiceImpl;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.framework.exception.PermissionDeniedException;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.service.IUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CaseAccessServiceTest {

    private final CaseRecordMapper records = mock(CaseRecordMapper.class);
    private final IUserService users = mock(IUserService.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ICaseReviewAccessService reviewAccess = mock(ICaseReviewAccessService.class);
    private final CaseAccessServiceImpl service = new CaseAccessServiceImpl(records, users, jdbc, reviewAccess);

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void shouldLimitOrdinaryViewersToCreatedOrRelatedCases() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(users.getUserPermissionsInCurrentTenant("user-a"))
                .thenReturn(List.of(permission(CaseRules.VIEW)));

        String sql = service.visible(context()).getCustomSqlSegment().toLowerCase();

        assertFalse(sql.contains("wf_task_candidate"));
        assertFalse(sql.contains("wf_approval_record"));
        assertTrue(sql.contains("create_by"));
    }

    @Test
    void shouldLimitOrdinaryEditorsToRelatedCases() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(users.getUserPermissionsInCurrentTenant("user-a"))
                .thenReturn(List.of(permission(CaseRules.EDIT)));

        String sql = service.visible(context()).getCustomSqlSegment().toLowerCase();

        assertTrue(sql.contains("create_by"));
        assertTrue(sql.contains("case_user_relation"));
        assertFalse(sql.contains("wf_approval_record"));
    }

    @Test
    void shouldGrantCaseManagerTenantScopedAccess() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(users.getUserPermissionsInCurrentTenant("user-a"))
                .thenReturn(List.of(permission(CaseRules.VIEW)));
        when(users.isCurrentTenantAdministrator("user-a")).thenReturn(true);

        String sql = service.visible(context()).getCustomSqlSegment().toLowerCase();

        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("delete_flag"));
        assertFalse(sql.contains("case_user_relation"));
    }

    @Test
    void shouldGiveRiskManagerPendingAndHistoricalReviewScopeWithinTenant() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(users.getUserPermissionsInCurrentTenant("user-a")).thenReturn(List.of(permission(CaseRules.VIEW)));
        when(reviewAccess.isRiskManager(org.mockito.ArgumentMatchers.any())).thenReturn(true);

        var query=service.visible(context());
        String sql=query.getCustomSqlSegment().toLowerCase();

        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("case_status"));
        assertTrue(query.getParamNameValuePairs().containsValue(CaseRules.CLOSE_RISK_PENDING));
        assertTrue(sql.contains("case_stage_instance"));
        assertTrue(sql.contains("reviewer_user_id"));
        assertTrue(sql.contains("case_contract_application"));
        assertTrue(sql.contains("application_status='pending'"));
        assertTrue(sql.contains("case_letter"));
        assertTrue(sql.contains("letter_status='pending'"));
    }

    @Test
    void operationLogIsVisibleOnlyToLeadRiskAndFinanceReviewers() {
        var row = new CaseRecord();
        row.setId("case-a");
        row.setTenantId("tenant-a");
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("tenant-a"), eq("case-a"), eq("user-a")))
                .thenReturn(0);

        assertFalse(service.canViewOperationLog(row, context()));
        when(reviewAccess.isRiskManager(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        assertTrue(service.canViewOperationLog(row, context()));
        when(reviewAccess.isRiskManager(org.mockito.ArgumentMatchers.any())).thenReturn(false);
        when(reviewAccess.isFinanceManager(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        assertTrue(service.canViewOperationLog(row, context()));
        when(reviewAccess.isFinanceManager(org.mockito.ArgumentMatchers.any())).thenReturn(false);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("tenant-a"), eq("case-a"), eq("user-a")))
                .thenReturn(1);
        assertTrue(service.canViewOperationLog(row, context()));
    }

    @Test
    void shouldRequireAnAssignedNonReviewerForDraftBusinessOperations() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(users.getUserPermissionsInCurrentTenant("user-a"))
                .thenReturn(List.of(permission(CaseRules.EDIT)));
        var row=new CaseRecord();row.setId("case-a");row.setTenantId("tenant-a");
        row.setCaseStatus(CaseRules.DRAFT);row.setCreateBy("user-a");

        assertThrows(IllegalArgumentException.class,() -> service.requireDraftHandler(row,context()));

        when(jdbc.queryForObject(anyString(),eq(Integer.class),eq("tenant-a"),eq("case-a"),eq("user-a")))
                .thenReturn(1);
        when(reviewAccess.isRiskManager(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        assertThrows(IllegalArgumentException.class,() -> service.requireDraftHandler(row,context()));
        when(reviewAccess.isRiskManager(org.mockito.ArgumentMatchers.any())).thenReturn(false);
        when(reviewAccess.isFinanceManager(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        assertThrows(IllegalArgumentException.class,() -> service.requireDraftHandler(row,context()));
        when(reviewAccess.isFinanceManager(org.mockito.ArgumentMatchers.any())).thenReturn(false);

        service.requireDraftHandler(row,context());
    }

    @Test
    void shouldKeepClosedCasesReadableButRejectLockedMutationAccess() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(users.getUserPermissionsInCurrentTenant("user-a")).thenReturn(List.of(permission(CaseRules.VIEW)));
        var row=new CaseRecord();row.setId("case-a");row.setTenantId("tenant-a");row.setCaseStatus(CaseRules.CLOSED_UNARCHIVED);
        when(records.selectOne(org.mockito.ArgumentMatchers.any())).thenReturn(row);

        assertSame(row,service.require("case-a",context(),false,null));
        assertThrows(IllegalArgumentException.class,() -> service.require("case-a",context(),true,null));
    }

    @Test
    void shouldRequireBothAdministratorAndEditForTenantWideChanges() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(users.getUserPermissionsInCurrentTenant("user-a")).thenReturn(List.of(permission(CaseRules.EDIT)));
        assertThrows(PermissionDeniedException.class, () -> service.requireAdministrator(context()));
        when(users.isCurrentTenantAdministrator("user-a")).thenReturn(true);
        service.requireAdministrator(context());
        when(users.getUserPermissionsInCurrentTenant("user-a")).thenReturn(List.of(permission(CaseRules.VIEW)));
        assertThrows(PermissionDeniedException.class, () -> service.requireAdministrator(context()));
        when(users.getUserPermissionsInCurrentTenant("user-a")).thenReturn(List.of());
        assertTrue(service.visible(context()).getCustomSqlSegment().contains("1=0"));
    }

    private static Permission permission(String code) {
        Permission permission = new Permission();
        permission.setPerms(code);
        return permission;
    }

    private static RequestContext context() {
        return RequestContext.builder()
                .tenantId("tenant-a")
                .userId("user-a")
                .username("user-a")
                .build();
    }
}
