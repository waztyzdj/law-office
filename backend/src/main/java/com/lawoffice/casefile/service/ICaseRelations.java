package com.lawoffice.casefile.service;

import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.req.CaseRequest.*;
import com.lawoffice.framework.dto.RequestContext;
import java.util.List;
import java.util.Map;

public interface ICaseRelations {
    /** 在已锁定的案件中同步参与人，并保存当前租户用户的名称快照。 */
    void members(CaseRecord row, List<Member> input, RequestContext ctx);
    /** 同步当前案件当事人，支持追加导入及草稿完整替换。 */
    void parties(CaseRecord row, List<Party> input, boolean append, RequestContext ctx);
    /** 查询参与人和脱敏当事人，用于详情与变更审计。 */
    Map<String,Object> read(CaseRecord row);
    /** 保存收案资料及提交成案审核前检查当前有效的必需参与人和当事人。 */
    void requireSubmittable(CaseRecord row);
}
