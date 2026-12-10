package com.lawoffice.casefile;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseNumberService;
import com.lawoffice.casefile.service.impl.CaseFileServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.entity.SysFileRelation;
import com.lawoffice.system.mapper.SysFileRelationMapper;
import com.lawoffice.system.req.FileUploadReq;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.service.IUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CaseFileServiceTest {
    private final ICaseAccessService access=mock(ICaseAccessService.class);
    private final ISysFilesService files=mock(ISysFilesService.class);
    private final SysFileRelationMapper relations=mock(SysFileRelationMapper.class);
    private final IUserService users=mock(IUserService.class);
    private final ICaseNumberService numbers=mock(ICaseNumberService.class);
    private final CaseFileServiceImpl service=new CaseFileServiceImpl(access,files,relations,users,numbers);
    private final RequestContext context=RequestContext.builder()
            .tenantId("tenant-a").userId("lawyer-a").username("lawyer-a").build();
    private final CaseRecord row=new CaseRecord();
    private final MockMultipartFile file=new MockMultipartFile("file","结案材料.pdf","application/pdf",new byte[]{1,2,3});

    @BeforeEach
    void setUp() {
        row.setId("case-a");row.setTenantId("tenant-a");row.setCaseStatus(CaseRules.CONTRACT_EFFECTIVE);
        when(access.require("case-a",context,true,null)).thenReturn(row);
        var permission=new Permission();permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant("lawyer-a")).thenReturn(List.of(permission));
    }

    @ParameterizedTest
    @ValueSource(strings={"closure_fee_receipt","closure_main_material","closure_result_document",
            "closure_report","closure_form","closure_other"})
    void shouldUploadEveryOptionalClosureCategoryWithServerOwnedCaseBinding(String purpose) {
        var request=uploadRequest(purpose);request.setBizType("other-module");request.setBizId("other-case");

        service.upload("case-a",file,request,context);

        assertEquals("case",request.getBizType());assertEquals("case-a",request.getBizId());
        assertEquals(purpose,request.getBizPurpose());
        verify(files).uploadFile("lawyer-a",file,request);
    }

    @ParameterizedTest
    @ValueSource(strings={"contract_approved","contract_effective","contract_terminated","close_rejected","processing","closing"})
    void shouldAllowClosureMaterialMaintenanceBeforeSubmission(String status) {
        row.setCaseStatus(status);
        assertTrue(service.canEditClosureMaterials(row,context));
        service.upload("case-a",file,uploadRequest("closure_report"),context);
        verify(files).uploadFile(anyString(),eq(file),any());
    }

    @ParameterizedTest
    @ValueSource(strings={"draft","intake_approved","contract_pending","close_risk_pending","close_finance_pending",
            "closed_unarchived","archive_pending","archived","canceled"})
    void shouldLockClosureMaterialsOutsideEditableStages(String status) {
        row.setCaseStatus(status);
        assertFalse(service.canEditClosureMaterials(row,context));
        assertThrows(IllegalArgumentException.class,
                () -> service.upload("case-a",file,uploadRequest("closure_report"),context));
        verifyNoInteractions(files);
    }

    @Test
    void shouldNotAllowTenantAdministratorWhoIsNotAHandlerToEditClosureMaterials() {
        doThrow(new IllegalArgumentException("非办理人")).when(access).requireHandler(row,context);

        assertFalse(service.canEditClosureMaterials(row,context));
        assertThrows(IllegalArgumentException.class,
                () -> service.upload("case-a",file,uploadRequest("closure_report"),context));

        verify(access,never()).requireAdministrator(context);
        verifyNoInteractions(files);
    }

    @Test
    void shouldRejectVisibleNonHandlerAndUsersWithoutEditPermission() {
        doThrow(new IllegalArgumentException("非办理人")).when(access).requireHandler(row,context);
        doThrow(new IllegalArgumentException("非管理员")).when(access).requireAdministrator(context);
        assertFalse(service.canEditClosureMaterials(row,context));
        assertThrows(IllegalArgumentException.class,
                () -> service.upload("case-a",file,uploadRequest("closure_report"),context));
        when(users.getUserPermissionsInCurrentTenant("lawyer-a")).thenReturn(List.of());
        assertFalse(service.canEditClosureMaterials(row,context));
        verifyNoInteractions(files);
    }

    @Test
    void shouldRejectUnknownCategoriesBeforeUploading() {
        assertThrows(IllegalArgumentException.class,
                () -> service.upload("case-a",file,uploadRequest("untrusted-category"),context));
        verifyNoInteractions(files,numbers);
    }

    @Test
    void shouldRejectExhaustedNumberBeforeSendingBytesToStorage() {
        when(numbers.allocateFileNumber(row,"closure_report")).thenThrow(new IllegalArgumentException("满号"));
        assertThrows(IllegalArgumentException.class,
                () -> service.upload("case-a",file,uploadRequest("closure_report"),context));
        verifyNoInteractions(files);
    }

    @Test
    void shouldUnbindClosureFileOnlyBeforeSubmission() {
        var relation=relation("closure_report");
        when(relations.selectOne(any())).thenReturn(relation);
        service.unbind("relation-a",context);
        verify(files).unbindFile("lawyer-a","relation-a");

        row.setCaseStatus(CaseRules.CLOSE_RISK_PENDING);
        assertThrows(IllegalArgumentException.class,() -> service.unbind("relation-a",context));
        verify(files,times(1)).unbindFile(anyString(),anyString());
    }

    @Test
    void shouldKeepContractRelationsReadOnlyThroughGenericAttachmentEndpoint() {
        row.setCaseStatus(CaseRules.PROCESSING);
        when(relations.selectOne(any())).thenReturn(relation("contract"));
        assertThrows(IllegalArgumentException.class,() -> service.unbind("relation-a",context));
        verifyNoInteractions(files);
    }

    @Test
    void shouldRequireWorkRecordOwnershipPathForMaterialsEvenForCaseHandlers() {
        row.setCaseStatus(CaseRules.PROCESSING);
        assertThrows(IllegalArgumentException.class, () -> service.upload("case-a", file, uploadRequest("work_record"), context));
        when(relations.selectOne(any())).thenReturn(relation("work_record"));
        assertThrows(IllegalArgumentException.class, () -> service.unbind("relation-a", context));
        verifyNoInteractions(files, numbers);
    }

    @Test
    void shouldPreserveUncategorizedLegacyAttachmentMaintenance() {
        row.setCaseStatus(CaseRules.PROCESSING);
        when(relations.selectOne(any())).thenReturn(relation(null));
        service.unbind("relation-a",context);
        verify(files).unbindFile("lawyer-a","relation-a");
    }

    private FileUploadReq uploadRequest(String purpose) {
        var request=new FileUploadReq();request.setBizPurpose(purpose);return request;
    }

    private SysFileRelation relation(String purpose) {
        var relation=new SysFileRelation();relation.setId("relation-a");relation.setTenantId("tenant-a");
        relation.setBizType("case");relation.setBizId("case-a");relation.setBizPurpose(purpose);return relation;
    }
}
