package com.lawoffice.casefile.service;

import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseInvoiceAllocation;
import com.lawoffice.framework.dto.RequestContext;

/** 案件申请审核的站内消息协作服务，与申请写入共用事务。 */
public interface ICaseApplicationNotificationService {
    /** 按申请业务类型通知当前租户主管，无有效收件人时拒绝提交，导航绑定案件与申请ID。 */
    void send(CaseRecord row, String bizType, String applicationId, String title, RequestContext context);

    /** 将同笔申请全部收件人的消息动作改为查看详情，保留原申请导航及历史消息。 */
    void complete(String bizType, String applicationId, RequestContext context);

    /** 向单个案件分配人员发送本人分配确认待办。 */
    void sendAllocationConsent(CaseRecord row, String invoiceId, CaseInvoiceAllocation allocation, RequestContext context);

    /** 确认或拒绝后完成该分配人员的待办动作。 */
    void completeAllocationConsent(CaseInvoiceAllocation allocation, RequestContext context);

    /** 分配异议退回后通知本案主办律师调整，消息导航绑定原申请。 */
    void sendAllocationAdjustment(CaseRecord row, String invoiceId, String leadUserId, RequestContext context);
}
