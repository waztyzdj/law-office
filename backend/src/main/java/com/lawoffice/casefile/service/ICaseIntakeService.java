package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseIntakeRequest.Save;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.vo.CaseIntakeDetailVO;
import com.lawoffice.framework.dto.RequestContext;

public interface ICaseIntakeService {
    /** 查询当前用户可见案件的收案资料和委托人选项。 */
    CaseIntakeDetailVO detail(String caseId, RequestContext context);

    /** 保存已授权草稿案件的完整收案资料并推进版本，仍保留草稿状态，不提交审核。 */
    CaseIntakeDetailVO save(Save request, RequestContext context);

    /** 判断已授权案件的收案资料和当前有效当事人、参与人是否满足成案提交要求。 */
    boolean isReadyForSubmission(CaseRecord record);

    /** 对已授权案件重新校验收案资料及当前有效关系，不满足时拒绝成案提交。 */
    void requireReadyForSubmission(CaseRecord record);
}
