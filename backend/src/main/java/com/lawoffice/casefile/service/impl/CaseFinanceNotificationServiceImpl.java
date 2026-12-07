package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.constant.CaseFinanceRules;
import com.lawoffice.casefile.entity.CaseFinanceTransaction;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.service.ICaseFinanceNotificationService;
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
public class CaseFinanceNotificationServiceImpl implements ICaseFinanceNotificationService {
    private final ICaseReviewAccessService reviewAccess;
    private final IMessageService messages;
    private final SysMessageActionMapper messageActions;
    private final ObjectMapper json;

    @Override
    public void send(CaseRecord row,CaseFinanceTransaction receipt,RequestContext context) {
        List<String> receiverIds=reviewAccess.financeReviewerIds(context);
        if (receiverIds.isEmpty()) throw new IllegalArgumentException("当前租户未配置有效财务主管，请先分配财务主管人员");
        SendMessageReq request=new SendMessageReq();
        String title=transactionLabel(receipt.getTransactionType())+"待办："+row.getCaseNo();
        request.setTitle(title.length()>200 ? title.substring(0,200) : title);
        request.setContent("案件“"+row.getCaseTitle()+"”提交"+transactionLabel(receipt.getTransactionType())
                +"申请："+transactionAmount(receipt)+"，请打开案件财务信息审核。");
        request.setContentType(MessageConstants.CONTENT_TYPE_TEXT);
        request.setMessageType(MessageConstants.MESSAGE_TYPE_TODO);
        request.setPriority(MessageConstants.PRIORITY_NORMAL);
        request.setReceiverIds(receiverIds);
        request.setActions(List.of(buildAction(row,receipt)));
        // 与收款提交共享事务，通知失败时不留下孤立待办。
        messages.sendMessage(request,context.getUsername());
    }

    @Override
    public void complete(CaseFinanceTransaction receipt,RequestContext context) {
        messageActions.update(null,new LambdaUpdateWrapper<SysMessageAction>()
                .eq(SysMessageAction::getTenantId,receipt.getTenantId())
                .eq(SysMessageAction::getBizType,CaseFinanceRules.BIZ_TYPE)
                .eq(SysMessageAction::getBizId,receipt.getId()).eq(SysMessageAction::getDeleteFlag,0)
                .set(SysMessageAction::getActionName,"查看详情").set(SysMessageAction::getUpdateBy,context.getUsername())
                .set(SysMessageAction::getUpdateTime,LocalDateTime.now()));
    }

    /** 财务申请待办携带交易类型及记录 ID，前端据此打开对应申请，不接收外部目标地址。 */
    private MessageActionReq buildAction(CaseRecord row,CaseFinanceTransaction receipt) {
        MessageActionReq action=new MessageActionReq();
        action.setActionType(MessageConstants.ACTION_TYPE_INTERNAL_ROUTE);action.setActionName("审核财务申请");
        action.setRoutePath("/case/management");
        try { action.setRouteQuery(json.writeValueAsString(Map.of("caseId",row.getId(),"tab","finance",
                "requestType",receipt.getTransactionType(),"requestId",receipt.getId()))); }
        catch (JsonProcessingException e) { throw new IllegalStateException("财务待办参数序列化失败",e); }
        action.setBizType(CaseFinanceRules.BIZ_TYPE);action.setBizId(receipt.getId());
        action.setOpenType(MessageConstants.OPEN_TYPE_CURRENT);action.setSortOrder(1);
        return action;
    }

    private String transactionLabel(String transactionType) {
        return switch (transactionType) {
            case CaseFinanceRules.RECEIPT -> "收费";
            case CaseFinanceRules.REFUND -> "退费";
            case CaseFinanceRules.INVOICE_VOID -> "退票";
            case CaseFinanceRules.INVOICE_REFUND -> "退票退费";
            default -> "财务收支";
        };
    }

    private String transactionAmount(CaseFinanceTransaction transaction) {
        if (CaseFinanceRules.INVOICE_VOID.equals(transaction.getTransactionType())) {
            return "退票金额 "+transaction.getVoidAmount().toPlainString()+" 元";
        }
        if (CaseFinanceRules.INVOICE_REFUND.equals(transaction.getTransactionType())) {
            return "退款金额 "+transaction.getAmount().toPlainString()+" 元，退票金额 "+transaction.getVoidAmount().toPlainString()+" 元";
        }
        return transaction.getAmount().toPlainString()+" 元";
    }
}
