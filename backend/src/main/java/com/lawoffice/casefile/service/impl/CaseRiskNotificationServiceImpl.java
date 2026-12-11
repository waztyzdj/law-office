package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseStageInstance;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.ICaseRiskNotificationService;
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
public class CaseRiskNotificationServiceImpl implements ICaseRiskNotificationService {
    private final ICaseReviewAccessService reviewAccess;
    private final IMessageService messages;
    private final SysMessageActionMapper messageActions;
    private final ObjectMapper json;

    @Override
    public void send(CaseRecord row, CaseStageInstance stage, RequestContext context) {
        sendReview(row,stage,context,false);
    }

    @Override
    public void sendContract(CaseRecord row,CaseStageInstance stage,RequestContext context) {
        sendReview(row,stage,context,true);
    }

    /** 按待审阶段明确生成收案、结案或合同审核标题与待办动作。 */
    private void sendReview(CaseRecord row,CaseStageInstance stage,RequestContext context,boolean contract) {
        List<String> receiverIds=reviewAccess.riskReviewerIds(context);
        if (receiverIds.isEmpty()) throw new IllegalArgumentException("当前租户未配置有效的风控主管，请先为 fengkong 角色分配人员");
        boolean closure=CaseRules.STAGE_CLOSING.equals(stage.getStageCode());
        SendMessageReq request=new SendMessageReq();
        String title=(contract ? "合同风控审核待办：" : closure ? "结案审核待办：" : "案件风控审核待办：")+row.getCaseNo();
        request.setTitle(title.length()>200 ? title.substring(0,200) : title);
        request.setContent("案件“"+row.getCaseTitle()+"”"+(contract ? "已提交风控审核，请核对收案资料，上传 PDF 正式合同并审核。"
                : closure ? "已提交结案审核，请打开案件详情审核结案资料。" : "已提交风控审核，请打开案件详情进行审核。"));
        request.setContentType(MessageConstants.CONTENT_TYPE_TEXT);
        request.setMessageType(MessageConstants.MESSAGE_TYPE_TODO);
        request.setPriority(MessageConstants.PRIORITY_NORMAL);
        request.setReceiverIds(receiverIds);
        request.setActions(List.of(buildAction(row,stage)));
        // 待办与提交共用事务；消息创建失败必须回滚，避免出现无人收到通知的待审案件。
        messages.sendMessage(request,context.getUsername());
    }

    @Override
    public void complete(CaseStageInstance stage, RequestContext context) {
        messageActions.update(null,new LambdaUpdateWrapper<SysMessageAction>()
                .eq(SysMessageAction::getTenantId,stage.getTenantId())
                .eq(SysMessageAction::getBizType,bizType(stage))
                .eq(SysMessageAction::getBizId,stage.getId())
                .eq(SysMessageAction::getDeleteFlag,0)
                .set(SysMessageAction::getActionName,"查看详情")
                .set(SysMessageAction::getUpdateBy,context.getUsername())
                .set(SysMessageAction::getUpdateTime,LocalDateTime.now()));
    }

    /** 使用固定案件路由和服务端ID生成跳转参数，不允许请求指定任意目标地址。 */
    private MessageActionReq buildAction(CaseRecord row,CaseStageInstance stage) {
        MessageActionReq action=new MessageActionReq();
        action.setActionType(MessageConstants.ACTION_TYPE_INTERNAL_ROUTE);
        action.setActionName(CaseRules.STAGE_CONTRACT.equals(stage.getStageCode()) ? "合同审核"
                : CaseRules.STAGE_CLOSING.equals(stage.getStageCode()) ? "结案审核" : "风控审核");
        action.setRoutePath("/case/management");
        try { action.setRouteQuery(json.writeValueAsString(Map.of("caseId",row.getId()))); }
        catch (JsonProcessingException e) { throw new IllegalStateException("案件待办参数序列化失败",e); }
        action.setBizType(bizType(stage));
        action.setBizId(stage.getId());
        action.setOpenType(MessageConstants.OPEN_TYPE_CURRENT);
        action.setSortOrder(1);
        return action;
    }

    private String bizType(CaseStageInstance stage) {
        return CaseRules.STAGE_CONTRACT.equals(stage.getStageCode()) ? CaseRules.BIZ_TYPE_CONTRACT_REVIEW : CaseRules.BIZ_TYPE_RISK_REVIEW;
    }
}
