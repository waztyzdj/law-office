package com.lawoffice.casefile.service;

import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.framework.dto.RequestContext;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

public interface ICaseAccessService {
    /** 返回当前用户可见范围，覆盖列表、详情和文档中心。 */
    QueryWrapper<CaseRecord> visible(RequestContext ctx);
    /** 加载可见案件，写操作在当前事务内锁定主记录并检查版本。 */
    CaseRecord require(String id, RequestContext ctx, boolean lock, Long revision);
    /** 锁定并加载仅允许在已结案未归档状态下执行的卷宗归档动作。 */
    CaseRecord requireArchiveSubmission(String id, RequestContext ctx, Long revision);
    /** 变更办理中案件成员时，校验当前租户的管理员身份及案件编辑权限。 */
    void requireAdministrator(RequestContext ctx);
    /** 草稿业务操作仅允许本案主办、协办律师或律助，且不能以风控/财务审核身份代替办理身份。 */
    void requireDraftHandler(CaseRecord row, RequestContext ctx);
    /** 案件变更日志只对主办律师、风控主管和财务主管开放。 */
    boolean canViewOperationLog(CaseRecord row, RequestContext ctx);
    /** 校验操作日志的独立可见范围。 */
    void requireOperationLogAccess(CaseRecord row, RequestContext ctx);
    /** 校验草稿协作或办理中补充材料的人员范围。 */
    void requireHandler(CaseRecord row, RequestContext ctx);
}
