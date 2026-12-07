package com.lawoffice.casefile.service;

import com.lawoffice.casefile.entity.CaseFinanceTransaction;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.framework.dto.RequestContext;

/** 财务收款消息与业务待办使用同一笔收款ID。 */
public interface ICaseFinanceNotificationService {
    /** 通知当前租户有效财务主管；没有收件人时拒绝提交，避免产生无人处理的收款。 */
    void send(CaseRecord row,CaseFinanceTransaction receipt,RequestContext context);

    /** 确认后将全部收件人的同笔收款消息入口转为查看详情。 */
    void complete(CaseFinanceTransaction receipt,RequestContext context);
}
