package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseChangeRecord;
import com.lawoffice.casefile.entity.CaseIntakeClient;
import com.lawoffice.casefile.entity.CaseIntakeFee;
import com.lawoffice.casefile.entity.CaseIntakeInfo;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseChangeRecordMapper;
import com.lawoffice.casefile.mapper.CaseIntakeClientMapper;
import com.lawoffice.casefile.mapper.CaseIntakeFeeMapper;
import com.lawoffice.casefile.mapper.CaseIntakeInfoMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.req.CaseIntakeRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseRelations;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.impl.CaseIntakeServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CaseIntakeServiceTest {
    private final ICaseAccessService access = mock(ICaseAccessService.class);
    private final ICaseRelations relations = mock(ICaseRelations.class);
    private final CaseRecordMapper records = mock(CaseRecordMapper.class);
    private final CaseIntakeInfoMapper infos = mock(CaseIntakeInfoMapper.class);
    private final CaseIntakeClientMapper clients = mock(CaseIntakeClientMapper.class);
    private final CaseIntakeFeeMapper fees = mock(CaseIntakeFeeMapper.class);
    private final CaseChangeRecordMapper changes = mock(CaseChangeRecordMapper.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ObjectMapper json = new ObjectMapper();
    private final ICaseReviewAccessService operators = mock(ICaseReviewAccessService.class);
    private final RequestContext context = RequestContext.builder()
            .tenantId("tenant-a").userId("lawyer-a").username("lawyer-a").build();
    private final CaseIntakeServiceImpl service = new CaseIntakeServiceImpl(
            access, relations, records, infos, clients, fees, changes, jdbc, json, operators);
    private CaseRecord draft;

    @BeforeEach
    void setUp() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "case-intake-test");
        TableInfoHelper.initTableInfo(assistant, CaseRecord.class);
        TableInfoHelper.initTableInfo(assistant, CaseIntakeInfo.class);
        TableInfoHelper.initTableInfo(assistant, CaseIntakeClient.class);
        TableInfoHelper.initTableInfo(assistant, CaseIntakeFee.class);
        draft = record(CaseRules.DRAFT, 7L);
        when(access.require("case-a", context, true, 7L)).thenReturn(draft);
    }

    @Test
    void shouldRejectNonDraftBeforeWritingIntakeData() {
        draft.setCaseStatus(CaseRules.REVIEW);

        assertThrows(IllegalArgumentException.class, () -> service.save(validRequest(), context));

        verifyNoInteractions(records, infos, clients, fees, changes, jdbc);
        verify(access, never()).requireHandler(any(), any());
    }

    @Test
    void shouldRejectUnknownEntrustedStageBeforeQueryingClient() {
        var request = request(List.of("unknown_stage"), "1000.00", "500.00");

        assertThrows(IllegalArgumentException.class, () -> service.save(request, context));

        verifyNoInteractions(records, infos, clients, fees, changes, jdbc);
    }

    @ParameterizedTest
    @ValueSource(booleans={true,false})
    @SuppressWarnings("unchecked")
    void shouldPersistOptionalCountriesOnlyForOverseasCasesAndAcceptRiskAgencyFees(boolean overseas) {
        var source=validRequest();
        var info=new CaseIntakeRequest.CaseInfo(source.caseInfo().litigationStages(),false,overseas,"法院","陈述","  美国、日本  ");
        var fee=new CaseIntakeRequest.FeeInfo(overseas ? "risk_agency" : "semi_risk_agency",BigDecimal.ZERO,BigDecimal.ZERO,null);
        when(jdbc.query(anyString(),any(RowMapper.class),eq("tenant-a"),eq("case-a"),eq("party-a"))).thenReturn(List.of("客户"));
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);
        when(access.require("case-a",context,false,null)).thenReturn(record(CaseRules.DRAFT,8L));
        var existing=new CaseIntakeInfo();existing.setId("info-a");existing.setOverseasCountries("旧国家");
        when(infos.selectOne(any(Wrapper.class))).thenReturn(existing);
        service.save(new CaseIntakeRequest.Save("case-a",7L,info,source.clientInfo(),fee),context);
        var saved=ArgumentCaptor.forClass(CaseIntakeInfo.class);verify(infos).updateById(saved.capture());
        assertEquals(overseas ? "美国、日本" : null,saved.getValue().getOverseasCountries());
    }

    @Test
    void shouldRejectOverlongCountriesBeforeWriting() {
        var source=validRequest();var info=new CaseIntakeRequest.CaseInfo(source.caseInfo().litigationStages(),false,true,"法院","陈述","国".repeat(501));
        assertThrows(IllegalArgumentException.class,() -> service.save(new CaseIntakeRequest.Save("case-a",7L,info,source.clientInfo(),source.feeInfo()),context));
        verifyNoInteractions(infos,clients,fees,records);
    }

    @Test
    void shouldRejectDuplicateEntrustedStages() {
        var request = request(List.of("first_instance", "first_instance"), "1000.00", "500.00");

        var error = assertThrows(IllegalArgumentException.class, () -> service.save(request, context));

        assertTrue(error.getMessage().contains("不能重复"));
        verifyNoInteractions(records, infos, clients, fees, changes, jdbc);
    }

    @Test
    void shouldRejectNegativeTargetAmount() {
        var request = request(List.of("first_instance"), "-0.01", "500.00");

        assertThrows(IllegalArgumentException.class, () -> service.save(request, context));

        verifyNoInteractions(records, infos, clients, fees, changes, jdbc);
    }

    @Test
    void shouldRejectReceivableWithMoreThanTwoDecimalPlaces() {
        var request = request(List.of("first_instance"), "1000.00", "500.001");

        assertThrows(IllegalArgumentException.class, () -> service.save(request, context));

        verifyNoInteractions(records, infos, clients, fees, changes, jdbc);
    }

    @Test
    void shouldRejectAmountBeyondDatabasePrecision() {
        var request = request(List.of("first_instance"), "10000000000000.00", "500.00");

        assertThrows(IllegalArgumentException.class, () -> service.save(request, context));

        verifyNoInteractions(records, infos, clients, fees, changes, jdbc);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectClientWhoIsNotAnEntrustingPartyOfThisCase() {
        when(jdbc.query(anyString(), any(RowMapper.class), eq("tenant-a"), eq("case-a"), eq("party-a")))
                .thenReturn(List.of());

        var error = assertThrows(IllegalArgumentException.class, () -> service.save(validRequest(), context));

        assertTrue(error.getMessage().contains("本案委托人"));
        verify(jdbc).query(contains("r.relation_type='entrusting'"), any(RowMapper.class),
                eq("tenant-a"), eq("case-a"), eq("party-a"));
        verifyNoInteractions(records, infos, clients, fees, changes);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldSaveThreeSectionsWhileKeepingDraftAndAvoidCopyingContactIntoAudit() throws Exception {
        when(jdbc.query(anyString(), any(RowMapper.class), eq("tenant-a"), eq("case-a"), eq("party-a")))
                .thenReturn(List.of("客户甲"));
        when(records.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(access.require("case-a", context, false, null)).thenReturn(record(CaseRules.DRAFT, 8L));
        var savedInfo = new AtomicReference<CaseIntakeInfo>();
        var savedClient = new AtomicReference<CaseIntakeClient>();
        var savedFee = new AtomicReference<CaseIntakeFee>();
        when(infos.selectOne(any(Wrapper.class))).thenAnswer(call -> savedInfo.get());
        when(clients.selectOne(any(Wrapper.class))).thenAnswer(call -> savedClient.get());
        when(fees.selectOne(any(Wrapper.class))).thenAnswer(call -> savedFee.get());
        when(infos.insert(any(CaseIntakeInfo.class))).thenAnswer(call -> {
            savedInfo.set(call.getArgument(0)); return 1;
        });
        when(clients.insert(any(CaseIntakeClient.class))).thenAnswer(call -> {
            savedClient.set(call.getArgument(0)); return 1;
        });
        when(fees.insert(any(CaseIntakeFee.class))).thenAnswer(call -> {
            savedFee.set(call.getArgument(0)); return 1;
        });

        when(operators.operatorName(context)).thenReturn("王律师");
        var result = service.save(validRequest(), context);

        assertEquals("case-a", savedInfo.get().getCaseId());
        assertEquals("tenant-a", savedInfo.get().getTenantId());
        assertEquals(List.of("first_instance"), json.readValue(savedInfo.get().getLitigationStagesJson(), List.class));
        assertEquals("party-a", savedClient.get().getClientPartyId());
        assertEquals("客户甲", savedClient.get().getClientNameSnapshot());
        assertEquals("13800138000", savedClient.get().getPhone());
        assertEquals("tenant-a", savedClient.get().getTenantId());
        assertEquals("case-a", savedClient.get().getCaseId());
        assertEquals(new BigDecimal("500.00"), savedFee.get().getCumulativeReceivable());
        assertEquals("tenant-a", savedFee.get().getTenantId());
        assertEquals("case-a", savedFee.get().getCaseId());
        assertEquals(CaseRules.DRAFT, result.getCaseStatus());
        assertEquals(8L, result.getRevision());
        assertEquals(savedInfo.get().getCreateTime(), result.getReceivedAt());
        assertEquals("客户甲", result.getClientInfo().getClientName());
        verify(access).requireDraftHandler(draft, context);
        verify(relations).requireSubmittable(draft);

        ArgumentCaptor<Wrapper> update = ArgumentCaptor.forClass(Wrapper.class);
        verify(records).update(isNull(), update.capture());
        var wrapper = (LambdaUpdateWrapper<CaseRecord>) update.getValue();
        assertFalse(wrapper.getSqlSet().contains("case_status"));
        assertFalse(wrapper.getSqlSet().contains("current_stage"));
        assertAssignment(wrapper, "revision", 8L);
        assertFalse(wrapper.getSqlSet().contains("receive_date"));
        verify(jdbc, never()).update(anyString(), any(Object[].class));

        ArgumentCaptor<CaseChangeRecord> audit = ArgumentCaptor.forClass(CaseChangeRecord.class);
        verify(changes).insert(audit.capture());
        assertEquals("intake_save", audit.getValue().getOperationType());
        assertEquals("王律师", audit.getValue().getOperatorName());
        assertEquals(context.getUserId(), audit.getValue().getOperatorUserId());
        assertEquals("tenant-a", audit.getValue().getTenantId());
        assertEquals("case-a", audit.getValue().getCaseId());
        String snapshots = audit.getValue().getBeforeSnapshotJson() + audit.getValue().getAfterSnapshotJson();
        assertFalse(snapshots.contains("13800138000"));
        assertFalse(snapshots.contains("client@example.com"));
        assertFalse(snapshots.contains("客户住址"));
        assertFalse(snapshots.contains("案件陈述全文"));
        var after = json.readTree(audit.getValue().getAfterSnapshotJson());
        assertEquals(CaseRules.DRAFT, after.get("caseStatus").asText());
        assertEquals(8L, after.get("revision").asLong());
    }

    @Test
    void shouldDisableSubmissionWhenIntakeHasNotBeenSaved() {
        assertFalse(service.isReadyForSubmission(draft));
        var error = assertThrows(IllegalArgumentException.class, () -> service.requireReadyForSubmission(draft));
        assertTrue(error.getMessage().contains("先保存完整收案资料"));
        verifyNoInteractions(relations);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectSubmissionWhenSelectedClientWasRemovedByDraftEditing() {
        savedIntake();
        when(jdbc.query(anyString(), any(RowMapper.class), eq("tenant-a"), eq("case-a"), eq("party-a")))
                .thenReturn(List.of());

        assertFalse(service.isReadyForSubmission(draft));
        var error = assertThrows(IllegalArgumentException.class, () -> service.requireReadyForSubmission(draft));
        assertTrue(error.getMessage().contains("本案委托人"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRecheckCurrentParticipantsBeforeSubmission() {
        savedIntake();
        when(jdbc.query(anyString(), any(RowMapper.class), eq("tenant-a"), eq("case-a"), eq("party-a")))
                .thenReturn(List.of("客户甲"));
        doThrow(new IllegalArgumentException("提交前须指定一名主办律师"))
                .when(relations).requireSubmittable(draft);

        assertFalse(service.isReadyForSubmission(draft));
        assertThrows(IllegalArgumentException.class, () -> service.requireReadyForSubmission(draft));
        verify(relations, times(2)).requireSubmittable(draft);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowCompleteIntakeWithFalseFlagsAndZeroAmounts() {
        savedIntake();
        when(jdbc.query(anyString(), any(RowMapper.class), eq("tenant-a"), eq("case-a"), eq("party-a")))
                .thenReturn(List.of("客户甲"));

        assertTrue(service.isReadyForSubmission(draft));
        verify(relations).requireSubmittable(draft);
    }

    @SuppressWarnings("unchecked")
    private void savedIntake() {
        var info = new CaseIntakeInfo();
        info.setLitigationStagesJson("[\"first_instance\"]");
        info.setOverseasLegalService(false);
        info.setCourtName("审理法院");
        info.setCaseDescription("案件陈述");
        var client = new CaseIntakeClient();
        client.setClientPartyId("party-a");
        client.setPhone("13800138000");
        var fee = new CaseIntakeFee();
        fee.setFeeMethod("one_time");
        fee.setTargetAmount(BigDecimal.ZERO);
        fee.setCumulativeReceivable(BigDecimal.ZERO);
        when(infos.selectOne(any(Wrapper.class))).thenReturn(info);
        when(clients.selectOne(any(Wrapper.class))).thenReturn(client);
        when(fees.selectOne(any(Wrapper.class))).thenReturn(fee);
    }

    private static void assertAssignment(LambdaUpdateWrapper<CaseRecord> wrapper, String column, Object expected) {
        var matcher = Pattern.compile(Pattern.quote(column) + "\\s*=\\s*#\\{ew\\.paramNameValuePairs\\.(\\w+)}")
                .matcher(wrapper.getSqlSet());
        assertTrue(matcher.find(), "Missing update assignment for " + column);
        assertEquals(expected, wrapper.getParamNameValuePairs().get(matcher.group(1)));
    }

    private static CaseRecord record(String status, Long revision) {
        var record = new CaseRecord();
        record.setId("case-a"); record.setTenantId("tenant-a"); record.setCaseNo("案件编号");
        record.setCaseStatus(status); record.setCurrentStage(status); record.setRevision(revision);
        return record;
    }

    private static CaseIntakeRequest.Save validRequest() {
        return request(List.of("first_instance"), "1000.00", "500.00");
    }

    private static CaseIntakeRequest.Save request(List<String> stages, String target, String receivable) {
        return new CaseIntakeRequest.Save("case-a", 7L,
                new CaseIntakeRequest.CaseInfo(stages, false, false, "审理法院", "案件陈述全文"),
                new CaseIntakeRequest.ClientInfo("party-a", "13800138000", "client@example.com", "客户住址"),
                new CaseIntakeRequest.FeeInfo("one_time", new BigDecimal(target), new BigDecimal(receivable), "收费说明"));
    }
}
