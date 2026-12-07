package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.framework.dto.RequestContext;

import java.util.List;

/** 当前租户用户的快递地址簿能力，供合同和发票申请共用。 */
public interface ICaseUserAddressService {
    /** 查询当前用户在当前租户下的快递地址，默认地址排在前面。 */
    List<CaseInvoiceAddressVO> listForCurrentUser(RequestContext context);

    /** 新增或更新当前用户在当前租户下的地址；请求中的地址 ID 不可跨用户复用。 */
    CaseInvoiceAddressVO saveForCurrentUser(CaseInvoiceAddressRequest request, RequestContext context);
}
