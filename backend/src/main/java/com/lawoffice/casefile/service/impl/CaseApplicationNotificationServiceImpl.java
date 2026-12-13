package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseInvoiceAllocation;
import com.lawoffice.casefile.service.ICaseApplicationNotificationService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.message.constant.MessageConstants;
import com.lawoffice.message.entity.SysMessageAction;
import com.lawoffice.message.mapper.SysMessageActionMapper;
import com.lawoffice.message.req.MessageActionReq;
import com.lawoffice.message.req.SendMessageReq;
import com.lawoffice.message.service.IMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CaseApplicationNotificationServiceImpl implements ICaseApplicationNotificationService {
    private final ICaseReviewAccessService reviewAccess;
    private final IMessageService messages;
    private final SysMessageActionMapper messageActions;
    private final ObjectMapper json;

    @Override
    public void send(CaseRecord row, String bizType, String applicationId, String title, RequestContext context) {
        if (row==null || context==null || !java.util.Objects.equals(row.getTenantId(),context.getTenantId())) {
            throw new IllegalArgumentException("申请与当前租户不匹配");
        }
        String requestType=requestType(bizType);
        boolean finance=CaseApplicationRules.REQUEST_INVOICE.equals(requestType);
        List<String> receiverIds=finance ? reviewAccess.financeReviewerIds(context) : reviewAccess.riskReviewerIds(context);
        if (receiverIds.isEmpty()) throw new IllegalArgumentException(finance
                ? "当前租户未配置有效财务主管，请先分配财务主管人员"
                : "当前租户未配置有效风控主管，请先分配风控主管人员");
        SendMessageReq request=new SendMessageReq();
        String messageTitle=title+"："+row.getCaseNo();
        request.setTitle(messageTitle.length()>200 ? messageTitle.substring(0,200) : messageTitle);
        request.setContent("案件“"+row.getCaseTitle()+"”有新的"+title+"，请打开申请详情审核。");
        request.setContentType(MessageConstants.CONTENT_TYPE_TEXT);
        request.setMessageType(MessageConstants.MESSAGE_TYPE_TODO);
        request.setPriority(MessageConstants.PRIORITY_NORMAL);
        request.setReceiverIds(receiverIds);
        request.setActions(List.of(buildAction(row,bizType,applicationId,requestType)));
        // 消息失败必须回滚原申请，保证每个待审申请都有有效主管收件人。
        messages.sendMessage(request,context.getUsername());
    }

    @Override
    public void complete(String bizType, String applicationId, RequestContext context) {
        requestType(bizType);
        messageActions.update(null,new LambdaUpdateWrapper<SysMessageAction>()
                .eq(SysMessageAction::getTenantId,context.getTenantId())
                .eq(SysMessageAction::getBizType,bizType).eq(SysMessageAction::getBizId,applicationId)
                .eq(SysMessageAction::getDeleteFlag,0)
                .set(SysMessageAction::getActionName,"查看详情")
                .set(SysMessageAction::getUpdateBy,context.getUsername())
                .set(SysMessageAction::getUpdateTime,LocalDateTime.now()));
    }

    @Override
    public void sendAllocationConsent(CaseRecord row, String invoiceId, CaseInvoiceAllocation allocation, RequestContext context) {
        if (row==null || allocation==null || !java.util.Objects.equals(row.getTenantId(),context.getTenantId())
                || !java.util.Objects.equals(row.getId(),allocation.getCaseId())) {
            throw new IllegalArgumentException("发票分配与当前租户案件不匹配");
        }
        if ("lead_lawyer".equals(allocation.getSubjectType()) || !"pending".equals(allocation.getConsentStatus())) return;
        SendMessageReq request=new SendMessageReq();
        String title="发票分配确认："+row.getCaseNo();
        request.setTitle(title.length()>200 ? title.substring(0,200) : title);
        request.setContent("案件“"+row.getCaseTitle()+"”有一项分配给您的发票比例/金额，请核对并确认。");
        request.setContentType(MessageConstants.CONTENT_TYPE_TEXT);
        request.setMessageType(MessageConstants.MESSAGE_TYPE_TODO);
        request.setPriority(MessageConstants.PRIORITY_NORMAL);
        request.setReceiverIds(List.of(allocation.getSubjectId()));
        MessageActionReq action=buildAction(row,CaseApplicationRules.INVOICE_BIZ_TYPE,invoiceId,CaseApplicationRules.REQUEST_INVOICE);
        action.setActionName("确认分配");
        action.setBizType("case_invoice_allocation"); action.setBizId(allocation.getId());
        request.setActions(List.of(action));
        messages.sendMessage(request,context.getUsername());
    }

    @Override
    public void completeAllocationConsent(CaseInvoiceAllocation allocation, RequestContext context) {
        messageActions.update(null,new LambdaUpdateWrapper<SysMessageAction>()
                .eq(SysMessageAction::getTenantId,context.getTenantId())
                .eq(SysMessageAction::getBizType,"case_invoice_allocation").eq(SysMessageAction::getBizId,allocation.getId())
                .eq(SysMessageAction::getDeleteFlag,0).set(SysMessageAction::getActionName,"查看分配")
                .set(SysMessageAction::getUpdateBy,context.getUsername()).set(SysMessageAction::getUpdateTime,LocalDateTime.now()));
    }

    @Override
    public void sendAllocationAdjustment(CaseRecord row, String invoiceId, String leadUserId, RequestContext context) {
        if (row == null || !java.util.Objects.equals(row.getTenantId(), context.getTenantId())
                || !org.springframework.util.StringUtils.hasText(leadUserId)) {
            throw new IllegalArgumentException("发票退回缺少有效的主办律师");
        }
        SendMessageReq request = new SendMessageReq();
        String title = "发票分配退回：" + row.getCaseNo();
        request.setTitle(title.length() > 200 ? title.substring(0, 200) : title);
        request.setContent("案件“" + row.getCaseTitle() + "”的发票分配有人不同意，请调整分配后重新提交。");
        request.setContentType(MessageConstants.CONTENT_TYPE_TEXT);
        request.setMessageType(MessageConstants.MESSAGE_TYPE_TODO);
        request.setPriority(MessageConstants.PRIORITY_NORMAL);
        request.setReceiverIds(List.of(leadUserId));
        MessageActionReq action = buildAction(row, CaseApplicationRules.INVOICE_BIZ_TYPE, invoiceId,
                CaseApplicationRules.REQUEST_INVOICE);
        action.setActionName("调整分配");
        request.setActions(List.of(action));
        messages.sendMessage(request, context.getUsername());
    }

    /** 导航仅允许系统定义的申请类型，禁止调用方传入任意路由。 */
    private MessageActionReq buildAction(CaseRecord row, String bizType, String applicationId, String requestType) {
        MessageActionReq action=new MessageActionReq();
        action.setActionType(MessageConstants.ACTION_TYPE_INTERNAL_ROUTE);
        action.setActionName("审核申请");
        action.setRoutePath("/case/management");
        try {
            action.setRouteQuery(json.writeValueAsString(Map.of("caseId",row.getId(),
                    "requestType",requestType,"requestId",applicationId)));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("案件申请导航参数序列化失败",exception);
        }
        action.setBizType(bizType); action.setBizId(applicationId);
        action.setOpenType(MessageConstants.OPEN_TYPE_CURRENT); action.setSortOrder(1);
        return action;
    }

    /** 收件角色与申请类型保持固定映射，审核入口继续独立校验业务权限。 */
    private String requestType(String bizType) {
        return switch (bizType) {
            case CaseApplicationRules.CONTRACT_BIZ_TYPE -> CaseApplicationRules.REQUEST_CONTRACT;
            case CaseApplicationRules.LETTER_BIZ_TYPE -> CaseApplicationRules.REQUEST_LETTER;
            case CaseApplicationRules.INVOICE_BIZ_TYPE -> CaseApplicationRules.REQUEST_INVOICE;
            default -> throw new IllegalArgumentException("不支持的案件申请类型");
        };
    }
}
