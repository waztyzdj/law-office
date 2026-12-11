package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.*;
import com.lawoffice.casefile.mapper.*;
import com.lawoffice.casefile.req.CaseContractRequest;
import com.lawoffice.casefile.service.*;
import com.lawoffice.casefile.service.impl.CaseContractServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.vo.FileUploadVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CaseContractServiceTest {
    private final ICaseAccessService access=mock(ICaseAccessService.class);
    private final ICaseReviewAccessService reviewAccess=mock(ICaseReviewAccessService.class);
    private final ISysFilesService files=mock(ISysFilesService.class);
    private final ICaseRiskNotificationService notifications=mock(ICaseRiskNotificationService.class);
    private final CaseRecordMapper records=mock(CaseRecordMapper.class);
    private final CaseContractMapper contracts=mock(CaseContractMapper.class);
    private final CaseStageInstanceMapper stages=mock(CaseStageInstanceMapper.class);
    private final CaseBusinessActionMapper actions=mock(CaseBusinessActionMapper.class);
    private final IUserService users=mock(IUserService.class);
    private final ICaseNumberService numbers=mock(ICaseNumberService.class);
    private final CaseContractServiceImpl service=new CaseContractServiceImpl(access,reviewAccess,files,notifications,records,contracts,stages,actions,users,numbers);
    private final RequestContext context=RequestContext.builder().tenantId("tenant-a").userId("handler-a").username("handler-a").build();
    private final CaseRecord row=new CaseRecord();
    private final MockMultipartFile file=new MockMultipartFile("file","contract.pdf","application/pdf","%PDF-1.7\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        var metadata=new MapperBuilderAssistant(new MybatisConfiguration(),"case-contract-test");
        for (Class<?> entity:List.of(CaseRecord.class,CaseContract.class,CaseStageInstance.class,CaseBusinessAction.class)) {
            TableInfoHelper.initTableInfo(metadata,entity);
        }
        row.setId("case-a");row.setTenantId("tenant-a");row.setRevision(7L);row.setCaseStatus(CaseRules.INTAKE_APPROVED);
        row.setCurrentStage("contract");
        when(access.require(eq("case-a"),eq(context),anyBoolean(),any())).thenReturn(row);
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);
        when(reviewAccess.operatorName(context)).thenReturn("办理人甲");
        var permission=new Permission();permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant("handler-a")).thenReturn(List.of(permission));
        var uploaded=new FileUploadVO();uploaded.setFileId("file-a");uploaded.setRelationId("relation-a");uploaded.setFileName("contract.pdf");uploaded.setFileType("pdf");
        when(files.uploadFile(eq("handler-a"),any(),any())).thenReturn(uploaded);
        when(files.listFilesByBiz("case","case-a")).thenReturn(List.of(uploaded));
        when(numbers.allocateFileNumber(row,"contract")).thenReturn("HTN2611001001");
        doAnswer(invocation -> { uploaded.setFileNo(invocation.getArgument(2));return null; })
                .when(numbers).assignFileNumber(eq(row),eq(uploaded),anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectContractNumberExhaustionBeforeUploadingOrReplacingHistory() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);
        when(reviewAccess.isRiskManager(context)).thenReturn(true);
        when(stages.selectOne(any(Wrapper.class))).thenReturn(pendingStage());
        when(numbers.allocateFileNumber(row,"contract")).thenThrow(new IllegalArgumentException("满号"));
        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("formal"),file,context));
        verifyNoInteractions(files,contracts,notifications);
    }

    @ParameterizedTest
    @CsvSource({
            "contract.docx,application/pdf,%PDF-1.7",
            "contract.pdf,application/msword,%PDF-1.7",
            "contract.pdf,application/pdf,plain-text"
    })
    @SuppressWarnings("unchecked")
    void shouldRejectInvalidFormalPdfBeforeStoringIt(String name,String mime,String content) {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);
        when(reviewAccess.isRiskManager(context)).thenReturn(true);
        when(stages.selectOne(any(Wrapper.class))).thenReturn(pendingStage());
        var invalid=new MockMultipartFile("file",name,mime,content.getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("formal"),invalid,context));

        verifyNoInteractions(files,numbers,contracts,notifications);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldExposeTheStoredRelationNumberInFormalContractDetail() {
        var contract=new CaseContract();contract.setId("contract-a");contract.setFileRelationId("relation-a");
        contract.setContractType("formal");contract.setContractStatus("effective");contract.setContractVersion(1);
        when(contracts.selectList(any(Wrapper.class))).thenReturn(List.of(contract));
        var fileInfo=new FileUploadVO();fileInfo.setRelationId("relation-a");fileInfo.setFileId("file-a");
        fileInfo.setFileNo("HTN2611001007");fileInfo.setFileName("合同.pdf");
        when(files.listFilesByBiz("case","case-a")).thenReturn(List.of(fileInfo));
        assertEquals("HTN2611001007",service.detail("case-a",context).getFormalContracts().get(0).getFileNo());
    }

    @ParameterizedTest
    @ValueSource(strings={"intake_approved","contract_pending","contract_rejected"})
    void shouldRejectPreliminaryUploadsEvenForRiskManagers(String status) {
        row.setCaseStatus(status);
        when(reviewAccess.isRiskManager(context)).thenReturn(true);
        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("preliminary"),file,context));
        verifyNoInteractions(files,contracts,numbers,notifications);
    }

    @ParameterizedTest
    @ValueSource(strings={"intake_approved","contract_rejected"})
    @SuppressWarnings("unchecked")
    void shouldAllowManualSubmissionWithoutAnActiveDraft(String status) {
        row.setCaseStatus(status);

        var result = service.submit(new CaseContractRequest.Submit("case-a",7L),context);

        assertEquals(CaseRules.CONTRACT_PENDING,row.getCaseStatus());
        assertFalse(result.isCanSubmit());
        assertFalse(result.isCanUploadFormal());
        verify(notifications).sendContract(eq(row), any(CaseStageInstance.class), eq(context));
        verify(stages).insert(any(CaseStageInstance.class));
    }

    @Test
    void shouldRequireTheCurrentRiskRoleForFormalUpload() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);

        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("formal"),file,context));

        verifyNoInteractions(files,contracts,stages,notifications);
    }

    @Test
    void shouldRequireLeadLawyerForContractResubmission() {
        row.setCaseStatus(CaseRules.CONTRACT_REJECTED);
        doThrow(new IllegalArgumentException("仅主办律师")).when(access).requireHandler(row,context);

        assertThrows(IllegalArgumentException.class,() -> service.submit(new CaseContractRequest.Submit("case-a",7L),context));

        verifyNoInteractions(files,contracts,stages,notifications);
    }

    @Test
    void shouldRequireCaseEditPermissionEvenForRelatedHandlers() {
        var view=new Permission();view.setPerms(CaseRules.VIEW);
        when(users.getUserPermissionsInCurrentTenant("handler-a")).thenReturn(List.of(view));
        assertThrows(IllegalArgumentException.class,() -> service.submit(new CaseContractRequest.Submit("case-a",7L),context));
        verifyNoInteractions(files,contracts,stages,notifications);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldReplaceAllCurrentFormalFilesWithoutCreatingAnotherReview() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);when(reviewAccess.isRiskManager(context)).thenReturn(true);
        var pending=pendingStage();when(stages.selectOne(any(Wrapper.class))).thenReturn(pending);
        var first=formalContract();first.setId("formal-a");first.setFileRelationId("old-relation-a");
        var second=formalContract();second.setId("formal-b");second.setFileRelationId("old-relation-b");
        var historic=new CaseContract();historic.setId("legacy");historic.setContractType("preliminary");
        historic.setFileRelationId("legacy-relation");
        var action=new CaseBusinessAction();action.setRelatedId(first.getId());
        when(actions.selectList(any(Wrapper.class))).thenReturn(List.of(action));
        when(contracts.selectList(any(Wrapper.class))).thenReturn(List.of(first,second,historic));
        var firstFile=new FileUploadVO();firstFile.setRelationId(first.getFileRelationId());
        var secondFile=new FileUploadVO();secondFile.setRelationId(second.getFileRelationId());
        when(files.listFilesByBiz("case","case-a")).thenReturn(List.of(firstFile,secondFile));

        service.upload(uploadRequest("formal"),file,context);

        verify(files).unbindFile("handler-a","old-relation-a");verify(files).unbindFile("handler-a","old-relation-b");
        verify(contracts,never()).updateById(historic);
        verify(files,never()).unbindFile("handler-a","legacy-relation");
        assertEquals(1,first.getDeleteFlag());assertEquals(1,second.getDeleteFlag());
        verify(stages,never()).insert(any(CaseStageInstance.class));
        verifyNoInteractions(notifications);
        var query=ArgumentCaptor.forClass(Wrapper.class);verify(actions,atLeastOnce()).selectList(query.capture());
        assertTrue(query.getAllValues().stream().allMatch(wrapper -> wrapper.getSqlSegment().contains("stage_instance_id")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowRiskReviewToBeRejectedWithoutAFormalFileAndRetainItsHistory() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);when(reviewAccess.isRiskManager(context)).thenReturn(true);
        var pending=pendingStage();when(stages.selectOne(any(Wrapper.class))).thenReturn(pending);
        var before=service.detail("case-a",context);
        assertTrue(before.isCanReject());assertFalse(before.isCanApprove());

        var detail=service.reject(new CaseContractRequest.Reject("case-a",7L,"  请补全条款  "),context);

        assertEquals("rejected",pending.getStageStatus());assertEquals("handler-a",pending.getReviewerUserId());
        assertEquals("办理人甲",pending.getReviewerName());assertEquals("请补全条款",pending.getReviewComment());
        assertEquals(1L,pending.getRevision());assertNotNull(pending.getReviewedAt());
        assertEquals(CaseRules.CONTRACT_REJECTED,row.getCaseStatus());assertEquals("contract",row.getCurrentStage());assertEquals(8L,row.getRevision());
        assertFalse(detail.isCanReject());assertFalse(detail.isCanApprove());
        verify(notifications).complete(pending,context);verify(notifications,never()).sendContract(any(),any(),any());
        verify(files,never()).unbindFile(anyString(),anyString());
        var recorded=ArgumentCaptor.forClass(CaseBusinessAction.class);verify(actions).insert(recorded.capture());
        assertEquals(CaseRules.ACTION_CONTRACT_REJECT,recorded.getValue().getActionCode());
        assertEquals("rejected",recorded.getValue().getActionStatus());assertEquals(pending.getId(),recorded.getValue().getStageInstanceId());
        assertEquals("请补全条款",recorded.getValue().getRemark());
        assertThrows(IllegalArgumentException.class,() -> service.reject(new CaseContractRequest.Reject("case-a",8L,"再次退回"),context));
        verify(notifications,times(1)).complete(any(),any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings={"","   ","\t\r\n"})
    void shouldRequireANonBlankReasonWhenRejectingContracts(String comment) {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);when(reviewAccess.isRiskManager(context)).thenReturn(true);
        assertThrows(IllegalArgumentException.class,() -> service.reject(new CaseContractRequest.Reject("case-a",7L,comment),context));
        verifyNoInteractions(files,contracts,stages,actions,records,notifications);
    }

    @Test
    void shouldRejectAnOverlongContractRejectionReason() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);when(reviewAccess.isRiskManager(context)).thenReturn(true);
        assertThrows(IllegalArgumentException.class,() -> service.reject(new CaseContractRequest.Reject("case-a",7L,"退".repeat(2001)),context));
        verifyNoInteractions(files,contracts,stages,actions,records,notifications);
    }

    @Test
    void shouldRequireTheCurrentRiskRoleToRejectContracts() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);
        assertThrows(IllegalArgumentException.class,() -> service.reject(new CaseContractRequest.Reject("case-a",7L,"补充条款"),context));
        verifyNoInteractions(files,contracts,stages,actions,records,notifications);
    }

    @ParameterizedTest
    @ValueSource(strings={"draft","intake_approved","contract_rejected","contract_effective","archived"})
    void shouldRejectContractRejectionOutsideThePendingStatus(String status) {
        row.setCaseStatus(status);when(reviewAccess.isRiskManager(context)).thenReturn(true);
        assertThrows(IllegalArgumentException.class,() -> service.reject(new CaseContractRequest.Reject("case-a",7L,"补充条款"),context));
        verifyNoInteractions(files,contracts,stages,actions,records,notifications);
    }

    @Test
    void shouldRequireAPendingStageToRejectContracts() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);when(reviewAccess.isRiskManager(context)).thenReturn(true);
        assertThrows(IllegalArgumentException.class,() -> service.reject(new CaseContractRequest.Reject("case-a",7L,"补充条款"),context));
        verify(stages,never()).updateById(any(CaseStageInstance.class));verifyNoInteractions(files,contracts,actions,records,notifications);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectApprovalWithoutACurrentRoundFormalFile() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);when(reviewAccess.isRiskManager(context)).thenReturn(true);
        when(stages.selectOne(any(Wrapper.class))).thenReturn(pendingStage());

        assertThrows(IllegalArgumentException.class,() -> service.approve(new CaseContractRequest.Approve("case-a",7L,null),context));

        verify(records,never()).update(isNull(),any(Wrapper.class));verify(notifications,never()).complete(any(),any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldCompleteTheContractStageAfterTheCurrentFormalFileIsAvailable() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);when(reviewAccess.isRiskManager(context)).thenReturn(true);
        CaseStageInstance pending=pendingStage();when(stages.selectOne(any(Wrapper.class))).thenReturn(pending);
        var action=new CaseBusinessAction();action.setRelatedId("contract-a");when(actions.selectList(any(Wrapper.class))).thenReturn(List.of(action));
        var contract=new CaseContract();contract.setId("contract-a");contract.setContractType("formal");contract.setFileRelationId("relation-a");
        when(contracts.selectList(any(Wrapper.class))).thenReturn(List.of(contract));

        var oldFile=new FileUploadVO();oldFile.setFileName("old.doc");oldFile.setRelationId("relation-a");
        var pdfFile=new FileUploadVO();pdfFile.setFileName("contract.PDF");pdfFile.setRelationId("relation-a");
        when(files.listFilesByBiz("case","case-a")).thenReturn(List.of(oldFile));
        assertFalse(service.detail("case-a",context).isCanApprove());
        assertThrows(IllegalArgumentException.class,() -> service.approve(new CaseContractRequest.Approve("case-a",7L,null),context));
        when(files.listFilesByBiz("case","case-a")).thenReturn(List.of(pdfFile));
        var detail=service.approve(new CaseContractRequest.Approve("case-a",7L,"盖章确认"),context);

        assertEquals("effective",contract.getContractStatus());assertNotNull(contract.getEffectiveAt());
        assertEquals("approved",pending.getStageStatus());assertEquals("handler-a",pending.getReviewerUserId());
        assertEquals(CaseRules.CONTRACT_EFFECTIVE,row.getCaseStatus());assertEquals("closing",row.getCurrentStage());
        assertFalse(detail.isCanApprove());assertFalse(detail.isCanUploadFormal());
        verify(notifications).complete(pending,context);
        assertThrows(IllegalArgumentException.class,() -> service.approve(new CaseContractRequest.Approve("case-a",8L,null),context));
    }

    @Test
    void shouldCheckVersionBeforeAnyStorageOrWorkflowChange() {
        doThrow(new IllegalArgumentException("案件已更新")).when(access).require("case-a",context,true,7L);
        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("formal"),file,context));
        assertThrows(IllegalArgumentException.class,() -> service.submit(new CaseContractRequest.Submit("case-a",7L),context));
        assertThrows(IllegalArgumentException.class,() -> service.approve(new CaseContractRequest.Approve("case-a",7L,null),context));
        assertThrows(IllegalArgumentException.class,() -> service.reject(new CaseContractRequest.Reject("case-a",7L,"补充条款"),context));
        verifyNoInteractions(files,contracts,stages,actions,notifications);
    }

    @Test
    void shouldReturnNoContractCapabilitiesForVisibleDraftCases() {
        row.setCaseStatus(CaseRules.DRAFT);
        var detail=service.detail("case-a",context);
        assertFalse(detail.isCanUploadFormal());assertFalse(detail.isCanApprove());assertFalse(detail.isCanReject());
        assertTrue(detail.getFormalContracts().isEmpty());
    }

    private CaseStageInstance pendingStage() {
        var stage=new CaseStageInstance();stage.setId("stage-a");stage.setTenantId("tenant-a");stage.setCaseId("case-a");
        stage.setStageCode("contract");stage.setStageStatus("pending");stage.setAttemptNo(1);stage.setRevision(0L);return stage;
    }

    private CaseContract formalContract() {
        var contract=new CaseContract();contract.setId("formal-a");contract.setTenantId("tenant-a");contract.setCaseId("case-a");
        contract.setContractType("formal");contract.setContractStatus("pending");contract.setFileRelationId("relation-a");return contract;
    }

    private CaseContractRequest.Upload uploadRequest(String type) {
        var request=new CaseContractRequest.Upload();request.setCaseId("case-a");request.setRevision(7L);request.setContractType(type);return request;
    }
}
