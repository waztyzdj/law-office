package com.lawoffice.casefile.service;

import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseStageInstance;
import com.lawoffice.framework.dto.RequestContext;

/** 收案风控审核待办消息协作服务。 */
public interface ICaseRiskNotificationService {
    /** 向当前租户风控角色成员发送可打开案件详情的待办消息，没有有效收件人时拒绝提交。 */
    void send(CaseRecord row, CaseStageInstance stage, RequestContext context);

    /** 开启合同审核轮时通知当前租户风控主管查看收案资料并处理正式合同。 */
    void sendContract(CaseRecord row, CaseStageInstance stage, RequestContext context);

    /** 审核或撤销后将同次提交的消息动作转为只读详情入口。 */
    void complete(CaseStageInstance stage, RequestContext context);
}
