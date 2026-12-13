package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.impl.CaseApplicationNotificationServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.message.entity.SysMessageAction;
import com.lawoffice.message.mapper.SysMessageActionMapper;
import com.lawoffice.message.req.SendMessageReq;
import com.lawoffice.message.service.IMessageService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CaseApplicationNotificationServiceTest {
    private final ICaseReviewAccessService reviewers=mock(ICaseReviewAccessService.class);
    private final IMessageService messages=mock(IMessageService.class);
    private final SysMessageActionMapper actions=mock(SysMessageActionMapper.class);
    private final ObjectMapper json=new ObjectMapper();
    private final CaseApplicationNotificationServiceImpl service=new CaseApplicationNotificationServiceImpl(reviewers,messages,actions,json);
    private final RequestContext context=RequestContext.builder().tenantId("tenant-a").userId("handler").username("handler").build();

    @BeforeAll
    static void initializeMetadata() {
        var assistant=new MapperBuilderAssistant(new MybatisConfiguration(),"application-message-test");
        assistant.setCurrentNamespace(SysMessageActionMapper.class.getName());
        TableInfoHelper.initTableInfo(assistant,SysMessageAction.class);
    }

    @Test
    void shouldBindRiskMessagesToTheExactContractAndLetterApplications() throws Exception {
        when(reviewers.riskReviewerIds(context)).thenReturn(List.of("risk-a","risk-b"));

        service.send(row(),CaseApplicationRules.CONTRACT_BIZ_TYPE,"contract-request-a","合同申请审核",context);
        service.send(row(),CaseApplicationRules.LETTER_BIZ_TYPE,"letter-request-a","函件申请审核",context);

        var request=ArgumentCaptor.forClass(SendMessageReq.class);
        verify(messages,times(2)).sendMessage(request.capture(),eq(context.getUsername()));
        for (int index=0;index<2;index++) {
            var message=request.getAllValues().get(index);
            assertEquals(List.of("risk-a","risk-b"),message.getReceiverIds());
            var action=message.getActions().get(0);
            var query=json.readTree(action.getRouteQuery());
            assertEquals("/case/management",action.getRoutePath());
            assertEquals("case-a",query.get("caseId").asText());
            assertEquals(index==0 ? "contract" : "letter",query.get("requestType").asText());
            assertEquals(index==0 ? "contract-request-a" : "letter-request-a",query.get("requestId").asText());
            assertEquals(query.get("requestId").asText(),action.getBizId());
        }
        verify(reviewers,never()).financeReviewerIds(any());
    }

    @Test
    void shouldSendInvoiceApplicationsOnlyToCurrentTenantFinanceRecipients() throws Exception {
        when(reviewers.financeReviewerIds(context)).thenReturn(List.of("finance-a"));

        service.send(row(),CaseApplicationRules.INVOICE_BIZ_TYPE,"invoice-a","发票申请审核",context);

        var request=ArgumentCaptor.forClass(SendMessageReq.class);verify(messages).sendMessage(request.capture(),eq("handler"));
        assertEquals(List.of("finance-a"),request.getValue().getReceiverIds());
        assertEquals("invoice",json.readTree(request.getValue().getActions().get(0).getRouteQuery()).get("requestType").asText());
        verify(reviewers,never()).riskReviewerIds(any());
    }

    @Test
    void shouldReturnInvoiceAllocationAdjustmentToTheLeadLawyer() throws Exception {
        service.sendAllocationAdjustment(row(), "invoice-a", "lead-lawyer", context);

        var request = ArgumentCaptor.forClass(SendMessageReq.class);
        verify(messages).sendMessage(request.capture(), eq(context.getUsername()));
        assertEquals(List.of("lead-lawyer"), request.getValue().getReceiverIds());
        var action = request.getValue().getActions().get(0);
        assertEquals("调整分配", action.getActionName());
        assertEquals("case_invoice_application", action.getBizType());
        assertEquals("invoice-a", action.getBizId());
        assertEquals("/case/management", action.getRoutePath());
        var query = json.readTree(action.getRouteQuery());
        assertEquals("case-a", query.get("caseId").asText());
        assertEquals("invoice", query.get("requestType").asText());
        assertEquals("invoice-a", query.get("requestId").asText());
        verifyNoInteractions(reviewers);
    }

    @Test
    void shouldRejectAllocationAdjustmentWithoutATenantLeadLawyer() {
        var foreign = row();
        foreign.setTenantId("other-tenant");

        assertThrows(IllegalArgumentException.class, () ->
                service.sendAllocationAdjustment(row(), "invoice-a", " ", context));
        assertThrows(IllegalArgumentException.class, () ->
                service.sendAllocationAdjustment(foreign, "invoice-a", "lead-lawyer", context));

        verifyNoInteractions(messages, actions, reviewers);
    }

    @Test
    void shouldRefuseAnUnownedApplicationQueueOrUnknownBusinessType() {
        when(reviewers.financeReviewerIds(context)).thenReturn(List.of());
        when(reviewers.riskReviewerIds(context)).thenReturn(List.of());

        assertThrows(IllegalArgumentException.class,() -> service.send(row(),CaseApplicationRules.INVOICE_BIZ_TYPE,"invoice-a","发票申请审核",context));
        assertThrows(IllegalArgumentException.class,() -> service.send(row(),CaseApplicationRules.LETTER_BIZ_TYPE,"letter-a","函件申请审核",context));
        assertThrows(IllegalArgumentException.class,() -> service.send(row(),"arbitrary_route","a","申请",context));
        var foreign=row();foreign.setTenantId("other-tenant");
        assertThrows(IllegalArgumentException.class,() -> service.send(foreign,CaseApplicationRules.INVOICE_BIZ_TYPE,"invoice-other","申请",context));

        verifyNoInteractions(messages,actions);
    }

    @Test
    void shouldCompleteOnlyTheSameTenantBusinessTypeAndApplication() {
        service.complete(CaseApplicationRules.INVOICE_BIZ_TYPE,"invoice-a",context);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.Wrapper<SysMessageAction>> update=ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.Wrapper.class);
        verify(actions).update(isNull(),update.capture());
        assertTrue(update.getValue().getSqlSegment().contains("tenant_id"));
        var params=((com.baomidou.mybatisplus.core.conditions.AbstractWrapper<?,?,?>)update.getValue()).getParamNameValuePairs();
        assertTrue(params.containsValue("tenant-a"));
        assertTrue(params.containsValue("case_invoice_application"));
        assertTrue(params.containsValue("invoice-a"));
        verifyNoInteractions(messages);
    }

    private CaseRecord row() {
        var row=new CaseRecord();row.setId("case-a");row.setTenantId("tenant-a");
        row.setCaseNo("2026-001");row.setCaseTitle("测试案件");return row;
    }
}
