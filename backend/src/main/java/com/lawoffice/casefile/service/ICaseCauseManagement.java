package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseRequest.Cause;
import com.lawoffice.framework.dto.RequestContext;
import java.util.List;
import java.util.Map;

public interface ICaseCauseManagement {
    /** 按租户和案件类型查询案由树节点。 */
    List<Map<String,Object>> list(String category,RequestContext ctx);
    /** 新增或更新同分类、同租户节点。 */
    Map<String,Object> save(Cause req,RequestContext ctx);
    /** 仅删除没有子节点和案件引用的节点。 */
    void delete(String id,RequestContext ctx);
}
