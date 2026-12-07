package com.lawoffice.casefile.service;

import com.lawoffice.casefile.vo.CaseTodoVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.framework.vo.PageVO;

import java.util.Map;

public interface ICaseTodoService {
    /** 查询阶段、收款和合同/函件/发票申请的主管共享待办，或本人每次审核的已办记录。 */
    PageVO<CaseTodoVO> page(int pageNum, int pageSize, boolean done, RequestContext context);

    /** 按列头条件分页查询案件待办或本人已办记录。 */
    PageVO<CaseTodoVO> page(int pageNum, int pageSize, boolean done,
                            Map<String, Object> queryParams, RequestContext context);

    /** 统计当前租户及人员有权办理的共享待办，或本人已办数量。 */
    long count(boolean done, RequestContext context);
}
