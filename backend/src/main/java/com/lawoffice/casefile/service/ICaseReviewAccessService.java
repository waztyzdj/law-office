package com.lawoffice.casefile.service;

import com.lawoffice.framework.dto.RequestContext;

import java.util.List;

/** 当前租户案件主管角色与审核人员解析。 */
public interface ICaseReviewAccessService {
    /** 判断当前用户是否为有效风控主管。 */
    boolean isRiskManager(RequestContext context);

    /** 判断当前用户是否为有效财务主管。 */
    boolean isFinanceManager(RequestContext context);

    /** 返回当前租户 fengkong 角色下正常且有租户成员关系的用户ID。 */
    List<String> riskReviewerIds(RequestContext context);

    /** 返回当前租户财务主管角色下正常且有租户成员关系的用户ID。 */
    List<String> financeReviewerIds(RequestContext context);

    /** 返回当前用户真实姓名，无可用姓名时回退为账号。 */
    String operatorName(RequestContext context);
}
