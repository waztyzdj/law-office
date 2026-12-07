package com.lawoffice.casefile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseStageInstance;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.impl.CaseRiskNotificationServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.message.constant.MessageConstants;
import com.lawoffice.message.mapper.SysMessageActionMapper;
import com.lawoffice.message.req.SendMessageReq;
import com.lawoffice.message.service.IMessageService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CaseRiskNotificationServiceTest {
    private final ICaseReviewAccessService access=mock(ICaseReviewAccessService.class);
    private final IMessageService messages=mock(IMessageService.class);
    private final CaseRiskNotificationServiceImpl service=new CaseRiskNotificationServiceImpl(
            access,messages,mock(SysMessageActionMapper.class),new ObjectMapper());
    private final RequestContext context=RequestContext.builder().tenantId("tenant-a").userId("user-a").username("user-a").build();

    @Test
    void shouldSendTodoWithCaseDetailRouteToResolvedRiskRoleRecipients() throws Exception {
        when(access.riskReviewerIds(context)).thenReturn(List.of("risk-a","risk-b"));
        var row=new CaseRecord();row.setId("case-a");row.setCaseNo("2026-001");row.setCaseTitle("测试案件");
        var stage=new CaseStageInstance();stage.setId("stage-a");

        service.send(row,stage,context);

        var request=ArgumentCaptor.forClass(SendMessageReq.class);
        verify(messages).sendMessage(request.capture(),eq("user-a"));
        assertEquals(MessageConstants.MESSAGE_TYPE_TODO,request.getValue().getMessageType());
        assertEquals(List.of("risk-a","risk-b"),request.getValue().getReceiverIds());
        var action=request.getValue().getActions().get(0);
        assertEquals("/case/management",action.getRoutePath());
        assertEquals("case-a",new ObjectMapper().readTree(action.getRouteQuery()).get("caseId").asText());
        assertEquals("case_risk_review",action.getBizType());
        assertEquals("stage-a",action.getBizId());
    }

    @Test
    void shouldRejectSubmissionWithoutAnActiveRiskRoleRecipient() {
        when(access.riskReviewerIds(context)).thenReturn(List.of());

        assertThrows(IllegalArgumentException.class,() -> service.send(new CaseRecord(),new CaseStageInstance(),context));

        verifyNoInteractions(messages);
    }

    @Test
    void shouldReuseTheTodoMessageServiceForContractReview() throws Exception {
        when(access.riskReviewerIds(context)).thenReturn(List.of("risk-a"));
        var row=new CaseRecord();row.setId("case-a");row.setCaseNo("2026-001");row.setCaseTitle("测试案件");
        var stage=new CaseStageInstance();stage.setId("stage-contract");stage.setStageCode("contract");

        service.sendContract(row,stage,context);

        var request=ArgumentCaptor.forClass(SendMessageReq.class);verify(messages).sendMessage(request.capture(),eq("user-a"));
        assertEquals(MessageConstants.MESSAGE_TYPE_TODO,request.getValue().getMessageType());
        assertEquals("case_contract_review",request.getValue().getActions().get(0).getBizType());
        assertEquals("合同审核",request.getValue().getActions().get(0).getActionName());
        var action=request.getValue().getActions().get(0);
        assertEquals("/case/management",action.getRoutePath());
        assertEquals("case-a",new ObjectMapper().readTree(action.getRouteQuery()).get("caseId").asText());
        assertEquals("stage-contract",action.getBizId());
        assertEquals(MessageConstants.OPEN_TYPE_CURRENT,action.getOpenType());
    }

    @Test
    void shouldLabelClosureTodoAsClosureReview() {
        when(access.riskReviewerIds(context)).thenReturn(List.of("risk-a"));
        var row=new CaseRecord();row.setId("case-a");row.setCaseNo("2026-001");row.setCaseTitle("测试案件");
        var stage=new CaseStageInstance();stage.setId("stage-closing");stage.setStageCode("closing");

        service.send(row,stage,context);

        var request=ArgumentCaptor.forClass(SendMessageReq.class);verify(messages).sendMessage(request.capture(),eq("user-a"));
        assertEquals("结案审核待办：2026-001",request.getValue().getTitle());
        assertEquals("结案审核",request.getValue().getActions().get(0).getActionName());
    }
}
