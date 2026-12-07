package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseLifecycleRequest;
import com.lawoffice.casefile.vo.CaseLifecycleDetailVO;
import com.lawoffice.framework.dto.RequestContext;

public interface ICaseLifecycleService {
    /** 查询四阶段状态、当前用户可执行动作和动作记录。 */
    CaseLifecycleDetailVO detail(String caseId, RequestContext context);

    /** 在案件版本和阶段状态匹配时执行阶段动作，并写入阶段与动作审计。 */
    CaseLifecycleDetailVO action(CaseLifecycleRequest.Action request, RequestContext context);

    /** 仅当前租户风控主管可审核待审案件；首人审核即结束本次阶段尝试。 */
    CaseLifecycleDetailVO review(CaseLifecycleRequest.Review request, RequestContext context);

    /** 仅当前租户风控主管可审核已提交结案资料；通过后直接进入待归档阶段。 */
    CaseLifecycleDetailVO reviewClosure(CaseLifecycleRequest.Review request,RequestContext context);

    /** 按当前租户主管角色维护意见，姓名与时间始终由服务端生成。 */
    CaseLifecycleDetailVO saveOpinion(CaseLifecycleRequest.OpinionSave request, RequestContext context);

    /** 结案提交前按案件版本保存可选律师心得；空字符串清空，最多 2000 字。 */
    CaseLifecycleDetailVO saveInsight(CaseLifecycleRequest.InsightSave request, RequestContext context);
}
