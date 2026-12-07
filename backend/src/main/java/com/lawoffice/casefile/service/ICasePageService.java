package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.vo.CasePageVO;
import com.lawoffice.framework.dto.RequestContext;

public interface ICasePageService {
    /** 在当前租户可见范围内执行组合筛选、真实金额排序和分页，批量组装不含证件的列表摘要。 */
    CasePageVO page(CaseRequest.Page request,RequestContext context);

    /** 统计当前用户作为主办、协办、律助或业务员参与的有效案件数量。 */
    long countMine(RequestContext context);
}
