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
    private final MockMultipartFile file=new MockMultipartFile("file","contract.pdf","application/pdf",new byte[]{1,2,3});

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
        var uploaded=new FileUploadVO();uploaded.setFileId("file-a");uploaded.setRelationId("relation-a");uploaded.setFileName("contract.pdf");
        when(files.uploadFile(eq("handler-a"),any(),any())).thenReturn(uploaded);
        when(files.listFilesByBiz("case","case-a")).thenReturn(List.of(uploaded));
        when(numbers.allocateFileNumber(row,"contract")).thenReturn("HTN2611001001");
        doAnswer(invocation -> { uploaded.setFileNo(invocation.getArgument(2));return null; })
                .when(numbers).assignFileNumber(eq(row),eq(uploaded),anyString());
    }

    @Test
    void shouldSavePreliminaryAsDraftWithoutCreatingAReviewOrNotification() {
        service.upload(uploadRequest("preliminary"),file,context);
        var order=inOrder(numbers,files);
        order.verify(numbers).allocateFileNumber(row,"contract");
        order.verify(files).uploadFile(eq("handler-a"),eq(file),any());

        verify(stages,never()).insert(any(CaseStageInstance.class));
        verifyNoInteractions(notifications);
        var contract=ArgumentCaptor.forClass(CaseContract.class);verify(contracts).insert(contract.capture());
        assertEquals("relation-a",contract.getValue().getFileRelationId());assertEquals("preliminary",contract.getValue().getContractType());
        assertEquals("draft",contract.getValue().getContractStatus());assertEquals(1,contract.getValue().getContractVersion());
        assertEquals(CaseRules.INTAKE_APPROVED,row.getCaseStatus());assertEquals(8L,row.getRevision());
    }

    @Test
    void shouldRejectContractNumberExhaustionBeforeUploadingOrReplacingHistory() {
        when(numbers.allocateFileNumber(row,"contract")).thenThrow(new IllegalArgumentException("满号"));
        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("preliminary"),file,context));
        verifyNoInteractions(files,contracts,notifications);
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

    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectReplacingPreliminaryAfterTheReviewHasBeenSubmitted() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);
        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("preliminary"),file,context));
        verifyNoInteractions(files,stages,contracts,notifications);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldReplaceOnlyTheUnsubmittedDraftAndUnbindItsOldRelation() {
        var old=draftContract();old.setFileRelationId("relation-a");
        when(contracts.selectList(any(Wrapper.class))).thenReturn(List.of(old));

        service.upload(uploadRequest("preliminary"),file,context);

        verify(files).unbindFile("handler-a","relation-a");
        assertEquals(1,old.getDeleteFlag());verify(contracts).updateById(old);
        var query=ArgumentCaptor.forClass(Wrapper.class);verify(contracts,atLeastOnce()).selectList(query.capture());
        assertTrue(query.getAllValues().stream().anyMatch(wrapper -> wrapper.getSqlSegment().contains("stage_instance_id IS NOT NULL")));
        verifyNoInteractions(notifications);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTheSharedReviewOnlyWhenTheDraftIsManuallySubmitted() {
        var draft=draftContract();when(contracts.selectList(any(Wrapper.class))).thenReturn(List.of(draft));

        var result=service.submit(new CaseContractRequest.Submit("case-a",7L),context);

        assertEquals("pending",draft.getContractStatus());assertEquals(CaseRules.CONTRACT_PENDING,row.getCaseStatus());
        var stage=ArgumentCaptor.forClass(CaseStageInstance.class);verify(stages).insert(stage.capture());
        assertEquals("contract",stage.getValue().getStageCode());assertEquals(1,stage.getValue().getAttemptNo());
        verify(notifications).sendContract(row,stage.getValue(),context);
        var action=ArgumentCaptor.forClass(CaseBusinessAction.class);verify(actions).insert(action.capture());
        assertEquals("contract_submit",action.getValue().getActionCode());assertEquals(draft.getId(),action.getValue().getRelatedId());
        assertEquals(stage.getValue().getId(),action.getValue().getStageInstanceId());
        assertFalse(result.isCanUploadPreliminary());assertFalse(result.isCanSubmit());
        assertThrows(IllegalArgumentException.class,() -> service.submit(new CaseContractRequest.Submit("case-a",8L),context));
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowManualSubmissionWithoutAnActiveDraft() {
        when(contracts.selectList(any(Wrapper.class))).thenReturn(List.of());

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
    void shouldRequireRelatedHandlersForPreliminaryUpload() {
        doThrow(new IllegalArgumentException("仅办理人员")).when(access).requireHandler(row,context);
        doThrow(new IllegalArgumentException("仅管理员")).when(access).requireAdministrator(context);

        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("preliminary"),file,context));

        verifyNoInteractions(files,contracts,stages,notifications);
    }

    @Test
    void shouldNotAllowTenantAdministratorsToUploadPreliminary() {
        doThrow(new IllegalArgumentException("非本案办理人员")).when(access).requireHandler(row,context);

        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("preliminary"),file,context));

        verify(access,never()).requireAdministrator(context);
        verifyNoInteractions(files,contracts,stages,notifications);
    }

    @Test
    void shouldRequireCaseEditPermissionEvenForRelatedHandlers() {
        var view=new Permission();view.setPerms(CaseRules.VIEW);
        when(users.getUserPermissionsInCurrentTenant("handler-a")).thenReturn(List.of(view));
        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("preliminary"),file,context));
        assertThrows(IllegalArgumentException.class,() -> service.submit(new CaseContractRequest.Submit("case-a",7L),context));
        verifyNoInteractions(files,contracts,stages,notifications);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldReplaceAllCurrentFormalFilesWithoutReplacingPreliminaryOrCreatingAnotherReview() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);when(reviewAccess.isRiskManager(context)).thenReturn(true);
        var pending=pendingStage();when(stages.selectOne(any(Wrapper.class))).thenReturn(pending);
        var first=draftContract();first.setId("formal-a");first.setContractType("formal");first.setFileRelationId("old-relation-a");
        var second=draftContract();second.setId("formal-b");second.setContractType("formal");second.setFileRelationId("old-relation-b");
        var preliminary=draftContract();
        var action=new CaseBusinessAction();action.setRelatedId(first.getId());
        when(actions.selectList(any(Wrapper.class))).thenReturn(List.of(action));
        when(contracts.selectList(any(Wrapper.class))).thenReturn(List.of(first,second,preliminary));
        var firstFile=new FileUploadVO();firstFile.setRelationId(first.getFileRelationId());
        var secondFile=new FileUploadVO();secondFile.setRelationId(second.getFileRelationId());
        when(files.listFilesByBiz("case","case-a")).thenReturn(List.of(firstFile,secondFile));

        service.upload(uploadRequest("formal"),file,context);

        verify(files).unbindFile("handler-a","old-relation-a");verify(files).unbindFile("handler-a","old-relation-b");
        verify(files,never()).unbindFile("handler-a","relation-a");
        assertEquals(1,first.getDeleteFlag());assertEquals(1,second.getDeleteFlag());assertNull(preliminary.getDeleteFlag());
        verify(contracts,never()).updateById(preliminary);verify(stages,never()).insert(any(CaseStageInstance.class));
        verifyNoInteractions(notifications);
        var query=ArgumentCaptor.forClass(Wrapper.class);verify(actions,atLeastOnce()).selectList(query.capture());
        assertTrue(query.getAllValues().stream().allMatch(wrapper -> wrapper.getSqlSegment().contains("stage_instance_id")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowRiskReviewToBeRejectedWithoutAFormalFileAndRetainItsHistory() {
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);when(reviewAccess.isRiskManager(context)).thenReturn(true);
        var pending=pendingStage();when(stages.selectOne(any(Wrapper.class))).thenReturn(pending);
        var preliminary=draftContract();preliminary.setContractStatus("pending");preliminary.setRequiredFlag(1);
        var action=new CaseBusinessAction();action.setRelatedId(preliminary.getId());
        when(actions.selectList(any(Wrapper.class))).thenReturn(List.of(action));
        when(contracts.selectList(any(Wrapper.class))).thenReturn(List.of(preliminary));
        var before=service.detail("case-a",context);
        assertTrue(before.isCanReject());assertFalse(before.isCanApprove());

        var detail=service.reject(new CaseContractRequest.Reject("case-a",7L,"  请补全条款  "),context);

        assertEquals("rejected",preliminary.getContractStatus());assertEquals(0,preliminary.getRequiredFlag());
        assertEquals("handler-a",preliminary.getReviewUserId());assertEquals("请补全条款",preliminary.getReviewComment());
        assertNotNull(preliminary.getReviewedAt());assertEquals(0,preliminary.getDeleteFlag());
        assertEquals("rejected",pending.getStageStatus());assertEquals("handler-a",pending.getReviewerUserId());
        assertEquals("办理人甲",pending.getReviewerName());assertEquals("请补全条款",pending.getReviewComment());
        assertEquals(1L,pending.getRevision());assertNotNull(pending.getReviewedAt());
        assertEquals(CaseRules.CONTRACT_REJECTED,row.getCaseStatus());assertEquals("contract",row.getCurrentStage());assertEquals(8L,row.getRevision());
        assertFalse(detail.isCanReject());assertFalse(detail.isCanApprove());assertTrue(detail.isCanUploadPreliminary());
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
        var preliminary=new CaseContract();preliminary.setId("contract-b");preliminary.setContractType("preliminary");preliminary.setFileRelationId("relation-a");
        when(contracts.selectList(any(Wrapper.class))).thenReturn(List.of(contract,preliminary));

        var detail=service.approve(new CaseContractRequest.Approve("case-a",7L,"盖章确认"),context);

        assertEquals("effective",contract.getContractStatus());assertNotNull(contract.getEffectiveAt());
        assertEquals("approved",pending.getStageStatus());assertEquals("handler-a",pending.getReviewerUserId());
        assertEquals(CaseRules.CONTRACT_EFFECTIVE,row.getCaseStatus());assertEquals("closing",row.getCurrentStage());
        assertFalse(detail.isCanApprove());assertFalse(detail.isCanUploadFormal());assertFalse(detail.isCanUploadPreliminary());
        verify(notifications).complete(pending,context);
        assertThrows(IllegalArgumentException.class,() -> service.approve(new CaseContractRequest.Approve("case-a",8L,null),context));
    }

    @Test
    void shouldCheckVersionBeforeAnyStorageOrWorkflowChange() {
        doThrow(new IllegalArgumentException("案件已更新")).when(access).require("case-a",context,true,7L);
        assertThrows(IllegalArgumentException.class,() -> service.upload(uploadRequest("preliminary"),file,context));
        assertThrows(IllegalArgumentException.class,() -> service.submit(new CaseContractRequest.Submit("case-a",7L),context));
        assertThrows(IllegalArgumentException.class,() -> service.approve(new CaseContractRequest.Approve("case-a",7L,null),context));
        assertThrows(IllegalArgumentException.class,() -> service.reject(new CaseContractRequest.Reject("case-a",7L,"补充条款"),context));
        verifyNoInteractions(files,contracts,stages,actions,notifications);
    }

    @Test
    void shouldReturnNoContractCapabilitiesForVisibleDraftCases() {
        row.setCaseStatus(CaseRules.DRAFT);
        var detail=service.detail("case-a",context);
        assertFalse(detail.isCanUploadPreliminary());assertFalse(detail.isCanUploadFormal());assertFalse(detail.isCanApprove());assertFalse(detail.isCanReject());
        assertTrue(detail.getPreliminaryContracts().isEmpty());assertTrue(detail.getFormalContracts().isEmpty());
    }

    private CaseStageInstance pendingStage() {
        var stage=new CaseStageInstance();stage.setId("stage-a");stage.setTenantId("tenant-a");stage.setCaseId("case-a");
        stage.setStageCode("contract");stage.setStageStatus("pending");stage.setAttemptNo(1);stage.setRevision(0L);return stage;
    }

    private CaseContract draftContract() {
        var contract=new CaseContract();contract.setId("draft-a");contract.setTenantId("tenant-a");contract.setCaseId("case-a");
        contract.setContractType("preliminary");contract.setContractStatus("draft");contract.setFileRelationId("relation-a");return contract;
    }

    private CaseContractRequest.Upload uploadRequest(String type) {
        var request=new CaseContractRequest.Upload();request.setCaseId("case-a");request.setRevision(7L);request.setContractType(type);return request;
    }
}
