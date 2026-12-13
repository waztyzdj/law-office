package com.lawoffice.casefile;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseInvoiceAddress;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseInvoiceAddressMapper;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.impl.CaseUserAddressServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.service.IUserService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CaseUserAddressServiceTest {
    private final CaseInvoiceAddressMapper addresses = mock(CaseInvoiceAddressMapper.class);
    private final ICaseAccessService access = mock(ICaseAccessService.class);
    private final ICaseReviewAccessService reviewers = mock(ICaseReviewAccessService.class);
    private final IUserService users = mock(IUserService.class);
    private final CaseUserAddressServiceImpl service = new CaseUserAddressServiceImpl(addresses, access, reviewers, users);
    private final RequestContext context = RequestContext.builder()
            .tenantId("tenant-a").userId("lawyer-a").username("lawyer-a").build();

    @Test
    void shouldSaveAddressForCurrentTenantUser() {
        var row = caseRecord();
        grantEditAndHandler(row);
        when(addresses.selectOne(any())).thenReturn(null);
        when(addresses.selectList(any())).thenReturn(List.of());

        var saved = service.saveForCurrentUser(addressRequest(null, false), context);

        assertNotNull(saved.getId());
        assertEquals("收件人", saved.getRecipientName());
        assertEquals("13800000000", saved.getRecipientPhone());
        var inserted = org.mockito.ArgumentCaptor.forClass(CaseInvoiceAddress.class);
        verify(addresses).insert(inserted.capture());
        assertEquals("tenant-a", inserted.getValue().getTenantId());
        assertEquals("lawyer-a", inserted.getValue().getUserId());
        verify(access).requireHandler(row, context);
    }

    @Test
    void shouldRejectAddressIdOwnedByAnotherUser() {
        var row = caseRecord();
        grantEditAndHandler(row);
        when(addresses.selectOne(any())).thenReturn(null);

        var error = assertThrows(IllegalArgumentException.class,
                () -> service.saveForCurrentUser(addressRequest("foreign-address", false), context));

        assertEquals("收件地址不存在或不属于当前用户", error.getMessage());
        verify(addresses, never()).insert(any());
        verify(addresses, never()).updateById(any());
    }

    @Test
    void shouldClearPreviousDefaultBeforeSavingNewDefault() {
        var row = caseRecord();
        grantEditAndHandler(row);
        var existing = new CaseInvoiceAddress();
        existing.setId("old-address");
        existing.setDefaultFlag(true);
        when(addresses.selectList(any())).thenReturn(List.of(existing));
        when(addresses.selectOne(any())).thenReturn(null);

        service.saveForCurrentUser(addressRequest(null, true), context);

        assertFalse(existing.getDefaultFlag());
        verify(addresses).updateById(existing);
        verify(addresses).insert(any(CaseInvoiceAddress.class));
    }

    @Test
    void shouldAllowFinanceReviewerToSaveOwnAddressForAccessibleWritableCase() {
        var row = caseRecord();
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(access.require("case-a", context, true, null)).thenReturn(row);
        when(addresses.selectOne(any())).thenReturn(null);
        when(addresses.selectList(any())).thenReturn(List.of());

        var saved = service.saveForInvoiceReview(addressRequest(null, false), context);

        assertEquals("收件人", saved.getRecipientName());
        var inserted = org.mockito.ArgumentCaptor.forClass(CaseInvoiceAddress.class);
        verify(addresses).insert(inserted.capture());
        assertEquals("tenant-a", inserted.getValue().getTenantId());
        assertEquals("lawyer-a", inserted.getValue().getUserId());
        verify(access).require("case-a", context, true, null);
        verify(access, never()).requireHandler(any(), any());
    }

    @Test
    void shouldRejectNonFinanceUserOnInvoiceReviewAddressEntry() {
        when(reviewers.isFinanceManager(context)).thenReturn(false);

        assertThrows(IllegalArgumentException.class,
                () -> service.saveForInvoiceReview(addressRequest(null, false), context));

        verifyNoInteractions(addresses);
        verify(access, never()).require(any(), any(), anyBoolean(), any());
    }

    @Test
    void shouldRejectFinanceAddressSaveWhenCaseIsReadOnly() {
        var row = caseRecord();
        row.setCaseStatus(CaseRules.ARCHIVED);
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(access.require("case-a", context, true, null)).thenReturn(row);

        assertThrows(IllegalArgumentException.class,
                () -> service.saveForInvoiceReview(addressRequest(null, false), context));

        verifyNoInteractions(addresses);
    }

    private void grantEditAndHandler(CaseRecord row) {
        var permission = new Permission();
        permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of(permission));
        when(access.require("case-a", context, false, null)).thenReturn(row);
    }

    private CaseRecord caseRecord() {
        var row = new CaseRecord();
        row.setId("case-a");
        row.setTenantId("tenant-a");
        return row;
    }

    private CaseInvoiceAddressRequest addressRequest(String id, boolean defaultFlag) {
        return new CaseInvoiceAddressRequest(id, "case-a", "收件人", "13800000000", "省", "市", "区",
                "详细地址", null, defaultFlag);
    }
}
