package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseBusinessAction;
import com.lawoffice.casefile.entity.CaseContract;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseStageInstance;
import com.lawoffice.casefile.entity.CaseOpinion;
import com.lawoffice.casefile.mapper.CaseBusinessActionMapper;
import com.lawoffice.casefile.service.ICaseContractService;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.mapper.CaseStageInstanceMapper;
import com.lawoffice.casefile.mapper.CaseOpinionMapper;
import com.lawoffice.casefile.req.CaseLifecycleRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseIntakeService;
import com.lawoffice.casefile.service.ICaseFileService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.ICaseRiskNotificationService;
import com.lawoffice.casefile.service.impl.CaseLifecycleServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CaseLifecycleServiceTest {
    private final ICaseAccessService access = mock(ICaseAccessService.class);
    private final ICaseIntakeService intake = mock(ICaseIntakeService.class);
    private final CaseRecordMapper records = mock(CaseRecordMapper.class);
    private final CaseStageInstanceMapper stages = mock(CaseStageInstanceMapper.class);
    private final CaseBusinessActionMapper actions = mock(CaseBusinessActionMapper.class);
    private final ICaseContractService contracts = mock(ICaseContractService.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CaseOpinionMapper opinions=mock(CaseOpinionMapper.class);
    private final ICaseReviewAccessService reviewAccess=mock(ICaseReviewAccessService.class);
    private final ICaseRiskNotificationService notifications=mock(ICaseRiskNotificationService.class);
    private final ICaseFileService caseFiles=mock(ICaseFileService.class);
    private final CaseLifecycleServiceImpl service = new CaseLifecycleServiceImpl(
            access, intake, records, stages, actions, contracts, jdbc, opinions, reviewAccess, notifications, caseFiles);
    private final RequestContext context = RequestContext.builder()
            .tenantId("tenant-a").userId("lawyer-a").username("lawyer-a").build();
    private CaseRecord draft;

    @BeforeEach
    void setUp() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "case-lifecycle-test");
        TableInfoHelper.initTableInfo(assistant, CaseRecord.class);
        TableInfoHelper.initTableInfo(assistant, CaseStageInstance.class);
        TableInfoHelper.initTableInfo(assistant, CaseBusinessAction.class);
        TableInfoHelper.initTableInfo(assistant, CaseContract.class);
        TableInfoHelper.initTableInfo(assistant, CaseOpinion.class);
        draft = new CaseRecord();
        draft.setId("case-a");
        draft.setTenantId("tenant-a");
        draft.setCaseStatus(CaseRules.DRAFT);
        draft.setCurrentStage(CaseRules.STAGE_INTAKE);
        draft.setRevision(7L);
        when(access.require("case-a", context, false, null)).thenReturn(draft);
        when(access.require("case-a", context, true, null)).thenReturn(draft);
        when(access.require("case-a", context, true, 7L)).thenReturn(draft);
        doAnswer(call -> {
            draft.setCaseStatus(CaseRules.CONTRACT_PENDING);
            draft.setCurrentStage(CaseRules.STAGE_CONTRACT);
            return null;
        }).when(contracts).startReview(draft,context);
    }

    @Test
    void shouldDisableSubmitUntilIntakeIsReady() {
        var result = service.detail("case-a", context);

        var submit = result.getActions().stream()
                .filter(action -> CaseRules.ACTION_INTAKE_SUBMIT.equals(action.getActionCode())).findFirst().orElseThrow();
        assertFalse(submit.isEnabled());
        assertTrue(result.getActions().stream()
                .filter(action -> CaseRules.ACTION_INTAKE_COLLECT.equals(action.getActionCode()))
                .findFirst().orElseThrow().isEnabled());
        verify(intake).isReadyForSubmission(draft);
    }

    @Test
    void shouldEnableSubmitAfterIntakeBecomesReady() {
        when(intake.isReadyForSubmission(draft)).thenReturn(true);

        var result = service.detail("case-a", context);

        assertTrue(result.getActions().stream()
                .filter(action -> CaseRules.ACTION_INTAKE_SUBMIT.equals(action.getActionCode()))
                .findFirst().orElseThrow().isEnabled());
    }

    @Test
    void shouldHideDraftActionsWhenTheUserHasNoAssignedBusinessRole() {
        doThrow(new IllegalArgumentException("仅本案办理律师或律助可操作草稿业务"))
                .when(access).requireDraftHandler(draft,context);

        var result=service.detail("case-a",context);

        assertTrue(result.getActions().isEmpty());
        verify(access,never()).requireAdministrator(context);
    }

    @Test
    void shouldRejectDraftSubmissionWhenTheUserLacksAssignedBusinessRole() {
        doThrow(new IllegalArgumentException("仅本案办理律师或律助可操作草稿业务"))
                .when(access).requireDraftHandler(draft,context);

        assertThrows(IllegalArgumentException.class,() -> service.action(submitRequest(),context));

        verifyNoInteractions(records,stages,actions,notifications);
    }

    @Test
    void shouldRevalidateIntakeWhenCallingSubmitDirectly() {
        doThrow(new IllegalArgumentException("收案资料已失效"))
                .when(intake).requireReadyForSubmission(draft);

        var error = assertThrows(IllegalArgumentException.class, () -> service.action(submitRequest(), context));

        assertEquals("收案资料已失效", error.getMessage());
        verifyNoInteractions(records, stages, actions, contracts, jdbc);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldCompleteIntakeAndStartContractReviewInOneSubmission() {
        when(records.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(reviewAccess.operatorName(context)).thenReturn("王律师");

        var result = service.action(submitRequest(), context);

        assertEquals(CaseRules.CONTRACT_PENDING, result.getCaseStatus());
        assertEquals(CaseRules.STAGE_CONTRACT, result.getCurrentStage());
        assertEquals(8L, result.getRevision());
        var stage = ArgumentCaptor.forClass(CaseStageInstance.class);
        var order = inOrder(intake, stages, records);
        order.verify(intake).requireReadyForSubmission(draft);
        order.verify(stages).selectList(any(Wrapper.class));
        order.verify(stages).insert(stage.capture());
        order.verify(records).update(isNull(), any(Wrapper.class));
        assertEquals("tenant-a", stage.getValue().getTenantId());
        assertEquals("case-a", stage.getValue().getCaseId());
        assertEquals(CaseRules.STAGE_INTAKE, stage.getValue().getStageCode());
        assertEquals("approved", stage.getValue().getStageStatus());
        assertEquals(1, stage.getValue().getAttemptNo());
        var action = ArgumentCaptor.forClass(CaseBusinessAction.class);
        verify(actions).insert(action.capture());
        assertEquals(CaseRules.ACTION_INTAKE_SUBMIT, action.getValue().getActionCode());
        assertEquals("completed", action.getValue().getActionStatus());
        assertEquals("王律师", action.getValue().getOperatorName());
        assertEquals(context.getUserId(), action.getValue().getOperatorUserId());
        assertEquals(stage.getValue().getId(), action.getValue().getStageInstanceId());
        verify(contracts).startReview(draft,context);
        verify(notifications,never()).send(any(),any(),any());
    }

    @Test
    void shouldRejectRepeatedSubmitOutsideDraft() {
        draft.setCaseStatus(CaseRules.REVIEW);

        assertThrows(IllegalArgumentException.class, () -> service.action(submitRequest(), context));

        verifyNoInteractions(intake, records, stages, actions, contracts, jdbc);
    }

    @Test
    void shouldRejectLegacyContractSubmissionInFavorOfTheUploadEndpoint() {
        draft.setCaseStatus(CaseRules.CONTRACT_REJECTED);
        assertFalse(service.detail("case-a", context).getActions().stream()
                .anyMatch(action -> CaseRules.ACTION_CONTRACT_SUBMIT.equals(action.getActionCode())));
        assertThrows(IllegalArgumentException.class,
                () -> service.action(actionRequest(CaseRules.ACTION_CONTRACT_SUBMIT),context));
    }

    @Test
    void shouldRejectContractRejectionThroughTheGenericLifecycleEndpoint() {
        draft.setCaseStatus(CaseRules.CONTRACT_PENDING);
        var error=assertThrows(IllegalArgumentException.class,
                () -> service.action(actionRequest(CaseRules.ACTION_CONTRACT_REJECT),context));
        assertTrue(error.getMessage().contains("对应业务栏目"));
        verifyNoInteractions(stages,records,actions,notifications);
    }

    @Test
    void shouldKeepContractRequirementWhenResubmittingRejectedContract() {
        draft.setCaseStatus(CaseRules.CONTRACT_REJECTED);

        var error = assertThrows(IllegalArgumentException.class,
                () -> service.action(actionRequest(CaseRules.ACTION_CONTRACT_SUBMIT), context));

        assertTrue(error.getMessage().contains("对应业务栏目"));
        verifyNoInteractions(stages, records);
    }

    @ParameterizedTest
    @ValueSource(strings = {"close_rejected", "closing"})
    @SuppressWarnings("unchecked")
    void shouldAllowDisplayedClosureSubmissionAfterRejectionOrLegacyClosing(String status) {
        draft.setCaseStatus(status);
        when(records.update(isNull(), any(Wrapper.class))).thenReturn(1);
        assertTrue(service.detail("case-a", context).getActions().stream()
                .anyMatch(action -> CaseRules.ACTION_CLOSURE_SUBMIT.equals(action.getActionCode())));

        var result = service.action(actionRequest(CaseRules.ACTION_CLOSURE_SUBMIT), context);

        assertEquals(CaseRules.CLOSE_RISK_PENDING, result.getCaseStatus());
        assertEquals(CaseRules.STAGE_CLOSING, result.getCurrentStage());
        var submitted = ArgumentCaptor.forClass(CaseStageInstance.class);
        verify(stages).insert(submitted.capture());
        assertEquals(CaseRules.STAGE_CLOSING, submitted.getValue().getStageCode());
        assertEquals("pending", submitted.getValue().getStageStatus());
        verify(notifications).send(draft, submitted.getValue(), context);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldSendClosureApprovalDirectlyToReadOnlyArchiveStage() {
        draft.setCaseStatus(CaseRules.CLOSE_RISK_PENDING);
        when(reviewAccess.isRiskManager(context)).thenReturn(true);
        when(reviewAccess.operatorName(context)).thenReturn("风控主管甲");
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);
        when(jdbc.update(anyString(),any(Object[].class))).thenReturn(1);
        var pending=new CaseStageInstance();pending.setId("closing-stage");pending.setTenantId("tenant-a");
        pending.setCaseId("case-a");pending.setStageCode(CaseRules.STAGE_CLOSING);pending.setStageStatus("pending");pending.setRevision(0L);
        when(stages.selectOne(any(Wrapper.class))).thenReturn(pending);

        var result=service.reviewClosure(new CaseLifecycleRequest.Review("case-a",7L,"approve","材料齐全"),context);

        assertEquals(CaseRules.CLOSED_UNARCHIVED,result.getCaseStatus());
        assertEquals(CaseRules.STAGE_ARCHIVE,result.getCurrentStage());
        assertTrue(result.isCanReviewClosure()==false);
        assertEquals("approved",pending.getStageStatus());
        verify(notifications).complete(pending,context);
        verify(jdbc).update(contains("UPDATE case_close_application"),any(Object[].class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectClosureAndReturnToEditableClosingStage() {
        draft.setCaseStatus(CaseRules.CLOSE_RISK_PENDING);
        when(reviewAccess.isRiskManager(context)).thenReturn(true);
        when(reviewAccess.operatorName(context)).thenReturn("风控主管甲");
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);
        when(jdbc.update(anyString(),any(Object[].class))).thenReturn(1);
        var pending=new CaseStageInstance();pending.setId("closing-stage");pending.setTenantId("tenant-a");
        pending.setCaseId("case-a");pending.setStageCode(CaseRules.STAGE_CLOSING);pending.setStageStatus("pending");pending.setRevision(0L);
        when(stages.selectOne(any(Wrapper.class))).thenReturn(pending);

        var result=service.reviewClosure(new CaseLifecycleRequest.Review("case-a",7L,"reject","请补充结案报告"),context);

        assertEquals(CaseRules.CLOSE_REJECTED,result.getCaseStatus());
        assertEquals(CaseRules.STAGE_CLOSING,result.getCurrentStage());
        assertEquals("rejected",pending.getStageStatus());
        assertEquals("请补充结案报告",pending.getReviewComment());
        verify(notifications).complete(pending,context);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldArchiveImmediatelyOnlyForCaseHandlers() {
        draft.setCaseStatus(CaseRules.CLOSED_UNARCHIVED);
        when(access.requireArchiveSubmission("case-a",context,7L)).thenReturn(draft);
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);

        var result=service.action(actionRequest(CaseRules.ACTION_ARCHIVE_SUBMIT),context);

        assertEquals(CaseRules.ARCHIVED,result.getCaseStatus());
        assertEquals(CaseRules.STAGE_ARCHIVE,result.getCurrentStage());
        verify(access,atLeastOnce()).requireHandler(draft,context);
        var stage=ArgumentCaptor.forClass(CaseStageInstance.class);verify(stages).insert(stage.capture());
        assertEquals("approved",stage.getValue().getStageStatus());
        verify(jdbc).update(contains("INSERT INTO case_archive_record"),any(Object[].class));
        verify(notifications,never()).send(any(),any(),any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveOptionalLawyerInsightAndAdvanceCaseRevision() {
        draft.setCaseStatus(CaseRules.CONTRACT_EFFECTIVE);
        when(caseFiles.canEditClosureMaterials(draft,context)).thenReturn(true);
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);

        var result=service.saveInsight(new CaseLifecycleRequest.InsightSave("case-a",7L,"心得".repeat(1000)),context);

        assertEquals(2000,result.getLawyerInsight().length());assertEquals(8L,result.getRevision());
        assertTrue(result.isCanEditClosureMaterials());
        verify(access).require("case-a",context,true,7L);
        verify(stages,never()).insert(any(CaseStageInstance.class));
        verifyNoInteractions(contracts,notifications);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldPersistClearedInsightAsNull() {
        draft.setLawyerInsight("原心得");
        when(caseFiles.canEditClosureMaterials(draft,context)).thenReturn(true);
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);

        var result=service.saveInsight(new CaseLifecycleRequest.InsightSave("case-a",7L,"  "),context);

        assertNull(result.getLawyerInsight());
        var update=ArgumentCaptor.forClass(Wrapper.class);verify(records).update(isNull(),update.capture());
        assertTrue(update.getValue().getSqlSet().contains("lawyer_insight="));
    }

    @Test
    void shouldRejectInsightWhenPermissionOrStateDisallowsEditing() {
        assertThrows(IllegalArgumentException.class,
                () -> service.saveInsight(new CaseLifecycleRequest.InsightSave("case-a",7L,"心得"),context));
        verifyNoInteractions(records);
    }

    @Test
    void shouldRejectOversizeOrStaleInsightBeforePersistence() {
        when(caseFiles.canEditClosureMaterials(draft,context)).thenReturn(true);
        assertThrows(IllegalArgumentException.class,
                () -> service.saveInsight(new CaseLifecycleRequest.InsightSave("case-a",7L,"字".repeat(2001)),context));
        when(access.require("case-a",context,true,6L)).thenThrow(new IllegalArgumentException("案件已更新"));
        assertThrows(IllegalArgumentException.class,
                () -> service.saveInsight(new CaseLifecycleRequest.InsightSave("case-a",6L,"心得"),context));
        verifyNoInteractions(records);
    }

    @Test
    void shouldStillRejectClosureResubmissionWhenRequiredContractsAreNotEffective() {
        draft.setCaseStatus(CaseRules.CLOSE_REJECTED);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("tenant-a"), eq("case-a"))).thenReturn(1);

        var error = assertThrows(IllegalArgumentException.class,
                () -> service.action(actionRequest(CaseRules.ACTION_CLOSURE_SUBMIT), context));

        assertTrue(error.getMessage().contains("必需合同未生效"));
        verifyNoInteractions(stages, records);
    }

    @Test
    void shouldDeriveOnlyIntakeCompleteBeforeFirstContractSubmission() {
        draft.setCaseStatus(CaseRules.INTAKE_APPROVED);

        var result = service.detail("case-a", context);

        assertEquals("approved", result.getStages().stream()
                .filter(stage -> CaseRules.STAGE_INTAKE.equals(stage.getStageCode())).findFirst().orElseThrow().getStageStatus());
        assertEquals("not_started", result.getStages().stream()
                .filter(stage -> CaseRules.STAGE_CONTRACT.equals(stage.getStageCode())).findFirst().orElseThrow().getStageStatus());
        assertEquals("not_started", result.getStages().stream()
                .filter(stage -> CaseRules.STAGE_CLOSING.equals(stage.getStageCode())).findFirst().orElseThrow().getStageStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"intake_rejected", "contract_rejected", "close_rejected"})
    void shouldDeriveRejectedStageWithoutHistoricalInstances(String status) {
        draft.setCaseStatus(status);
        String rejectedStage = CaseRules.INTAKE_REJECTED.equals(status) ? CaseRules.STAGE_INTAKE
                : CaseRules.CONTRACT_REJECTED.equals(status) ? CaseRules.STAGE_CONTRACT : CaseRules.STAGE_CLOSING;

        var result = service.detail("case-a", context);

        assertEquals("rejected", result.getStages().stream().filter(stage -> rejectedStage.equals(stage.getStageCode()))
                .findFirst().orElseThrow().getStageStatus());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldCompleteIntakeAndSaveServerGeneratedRiskOpinionWhenApproved() {
        CaseStageInstance pending=prepareRiskReview();

        var result=service.review(new CaseLifecycleRequest.Review("case-a",7L,"approve","核查通过"),context);

        assertEquals(CaseRules.CONTRACT_PENDING,result.getCaseStatus());
        verify(contracts).startReview(draft,context);
        assertEquals(CaseRules.STAGE_CONTRACT,result.getCurrentStage());
        assertEquals(8L,result.getRevision());
        assertEquals("approved",pending.getStageStatus());
        assertEquals("lawyer-a",pending.getReviewerUserId());
        assertEquals("风控主管甲",pending.getReviewerName());
        assertNotNull(pending.getReviewedAt());
        var opinion=ArgumentCaptor.forClass(CaseOpinion.class);
        verify(opinions).insert(opinion.capture());
        assertEquals("核查通过",opinion.getValue().getOpinion());
        assertEquals("风控主管甲",opinion.getValue().getReviewerName());
        assertEquals("tenant-a",opinion.getValue().getTenantId());
        verify(notifications).complete(pending,context);
    }

    @Test
    void shouldReturnRejectedIntakeToEditableAndSubmittableStage() {
        CaseStageInstance pending=prepareRiskReview();

        var result=service.review(new CaseLifecycleRequest.Review("case-a",7L,"reject","请补充客户信息"),context);

        assertEquals(CaseRules.INTAKE_REJECTED,result.getCaseStatus());
        assertEquals(CaseRules.STAGE_INTAKE,result.getCurrentStage());
        assertEquals("rejected",pending.getStageStatus());
        assertTrue(result.getActions().stream().anyMatch(action -> CaseRules.ACTION_EDIT_DRAFT.equals(action.getActionCode())));
        assertTrue(result.getActions().stream().anyMatch(action -> CaseRules.ACTION_INTAKE_SUBMIT.equals(action.getActionCode())));
    }

    @Test
    void shouldRejectDuplicateReviewAfterTheStageHasCompleted() {
        prepareRiskReview();
        service.review(new CaseLifecycleRequest.Review("case-a",7L,"approve","通过"),context);

        assertThrows(IllegalArgumentException.class,() ->
                service.review(new CaseLifecycleRequest.Review("case-a",7L,"approve","重复"),context));

        verify(stages,times(1)).updateById(any(CaseStageInstance.class));
    }

    @Test
    void shouldRequireRiskRoleAndRejectionReasonBeforeWritingAnyReview() {
        draft.setCaseStatus(CaseRules.REVIEW);
        assertThrows(IllegalArgumentException.class,() ->
                service.review(new CaseLifecycleRequest.Review("case-a",7L,"approve",null),context));
        when(reviewAccess.isRiskManager(context)).thenReturn(true);
        assertThrows(IllegalArgumentException.class,() ->
                service.review(new CaseLifecycleRequest.Review("case-a",7L,"reject","  "),context));
        verifyNoInteractions(stages,records,opinions,notifications);
    }

    @Test
    void shouldHonorVersionCheckBeforeReviewAndOpinionChanges() {
        doThrow(new IllegalArgumentException("案件已更新"))
                .when(access).require("case-a",context,true,7L);

        assertThrows(IllegalArgumentException.class,() ->
                service.review(new CaseLifecycleRequest.Review("case-a",7L,"approve","通过"),context));
        assertThrows(IllegalArgumentException.class,() ->
                service.saveOpinion(new CaseLifecycleRequest.OpinionSave("case-a",7L,"finance","意见"),context));
        verifyNoInteractions(reviewAccess,stages,records,opinions,notifications);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldOnlyAllowTheMatchingManagerToEditEachOpinionType() {
        when(reviewAccess.isRiskManager(context)).thenReturn(true);
        assertThrows(IllegalArgumentException.class,() ->
                service.saveOpinion(new CaseLifecycleRequest.OpinionSave("case-a",7L,"finance","财务意见"),context));
        verifyNoInteractions(opinions);
        when(reviewAccess.isFinanceManager(context)).thenReturn(true);
        when(reviewAccess.operatorName(context)).thenReturn("财务主管甲");
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);

        service.saveOpinion(new CaseLifecycleRequest.OpinionSave("case-a",7L,"finance"," 财务核对完成 "),context);

        var opinion=ArgumentCaptor.forClass(CaseOpinion.class);
        verify(opinions).insert(opinion.capture());
        assertEquals("finance",opinion.getValue().getOpinionType());
        assertEquals("财务核对完成",opinion.getValue().getOpinion());
        assertEquals("财务主管甲",opinion.getValue().getReviewerName());
        assertEquals("lawyer-a",opinion.getValue().getReviewerUserId());
        assertNotNull(opinion.getValue().getReviewedAt());
    }

    @Test
    void shouldRejectReviewAuditCodesThroughTheOrdinaryHandlerEndpoint() {
        assertThrows(IllegalArgumentException.class,() ->
                service.action(actionRequest(CaseRules.ACTION_INTAKE_APPROVE),context));
        verifyNoInteractions(stages,records,opinions,notifications);
    }

    @SuppressWarnings("unchecked")
    private CaseStageInstance prepareRiskReview() {
        draft.setCaseStatus(CaseRules.REVIEW);
        when(reviewAccess.isRiskManager(context)).thenReturn(true);
        when(reviewAccess.operatorName(context)).thenReturn("风控主管甲");
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);
        var pending=new CaseStageInstance();pending.setId("stage-a");pending.setTenantId("tenant-a");
        pending.setCaseId("case-a");pending.setStageCode("intake");pending.setStageStatus("pending");
        pending.setAttemptNo(1);pending.setRevision(0L);
        when(stages.selectOne(any(Wrapper.class))).thenReturn(pending);
        return pending;
    }

    private CaseLifecycleRequest.Action actionRequest(String code) {
        return new CaseLifecycleRequest.Action("case-a", 7L, code, null, null, null, null);
    }

    private CaseLifecycleRequest.Action submitRequest() {
        return new CaseLifecycleRequest.Action("case-a", 7L, CaseRules.ACTION_INTAKE_SUBMIT, null, null, null, null);
    }
}
