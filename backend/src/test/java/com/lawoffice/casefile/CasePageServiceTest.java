package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.impl.CasePageServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CasePageServiceTest {
    private final CaseRecordMapper records = mock(CaseRecordMapper.class);
    private final ICaseAccessService access = mock(ICaseAccessService.class);
    private final CasePageServiceImpl service = new CasePageServiceImpl(records, access, mock(JdbcTemplate.class));
    private final RequestContext context = RequestContext.builder().tenantId("tenant").userId("viewer").build();

    @Test
    void shouldFilterByValidatedCurrentStageUsingBoundParameterAndLegacyFallbackStatuses() {
        QueryWrapper<CaseRecord> query = buildQuery("contract");
        String sql = query.getSqlSegment();

        assertTrue(sql.contains("WHEN case_record.current_stage IN ('intake','contract','closing','archive') THEN case_record.current_stage"));
        assertTrue(sql.contains("WHEN case_record.case_status IN ('contract_pending','contract_approved','contract_rejected','contract_changing','contract_terminating','contract_effective','contract_terminated','processing') THEN 'contract'"));
        assertEquals(1, query.getParamNameValuePairs().size());
        assertTrue(query.getParamNameValuePairs().containsValue("contract"));
    }

    @Test
    void shouldKeepFallbackGroupsForOlderCasesWithoutNormalizedStageSnapshot() {
        QueryWrapper<CaseRecord> query = buildQuery("intake");
        String sql = query.getSqlSegment();

        assertTrue(sql.contains("WHEN case_record.case_status IN ('draft','risk_review','intake_approved','intake_rejected') THEN 'intake'"));
        assertTrue(sql.contains("WHEN case_record.case_status IN ('close_risk_pending','close_finance_pending','close_rejected','closing') THEN 'closing'"));
        assertTrue(sql.contains("WHEN case_record.case_status IN ('close_finance_pending','closed_unarchived','archive_pending','archived') THEN 'archive'"));
        assertTrue(sql.contains("ELSE 'archive' END"));
        assertTrue(query.getParamNameValuePairs().containsValue("intake"));
    }

    @Test
    void shouldRejectUnknownStageCodesAtRequestValidationBoundary() {
        var request = new CaseRequest.Page();
        request.setCurrentStage("processing");
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var violations = validatorFactory.getValidator().validate(request);
            assertTrue(violations.stream().anyMatch(violation ->
                    "currentStage".equals(violation.getPropertyPath().toString())));
        }
    }

    @Test
    void shouldCountCurrentUsersActiveHandlerCasesWithinVisibleScope() {
        when(access.visible(context)).thenReturn(new QueryWrapper<>());
        when(records.selectCount(any())).thenReturn(3L);

        assertEquals(3L, service.countMine(context));
        verify(records).selectCount(any());

        var request = new CaseRequest.Page();
        request.setScope("mine");
        QueryWrapper<CaseRecord> query = ReflectionTestUtils.invokeMethod(service, "buildQuery", request, context);
        assertTrue(query.getSqlSegment().contains("case_user_relation"));
        assertTrue(query.getSqlSegment().contains("business_manager"));
        assertTrue(query.getParamNameValuePairs().containsValue("viewer"));
    }

    @SuppressWarnings("unchecked")
    private QueryWrapper<CaseRecord> buildQuery(String currentStage) {
        when(access.visible(context)).thenReturn(new QueryWrapper<>());
        var request = new CaseRequest.Page();
        request.setCurrentStage(currentStage);
        return ReflectionTestUtils.invokeMethod(service, "buildQuery", request, context);
    }
}
