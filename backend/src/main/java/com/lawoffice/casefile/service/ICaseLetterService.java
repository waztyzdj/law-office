package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseLetterRequest;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.casefile.vo.CaseLetterVO;
import com.lawoffice.framework.dto.RequestContext;
import java.util.List;

/** 案件函件申请及共享风控审核运行时。 */
public interface ICaseLetterService {
    /** 查询申请所需案件快照、并发版本和当前申请能力。 */
    CaseLetterVO.Options options(String caseId,RequestContext context);
    /** 办理人或管理员在案件锁与版本保护下提交真实函件申请，并通知风控主管。 */
    CaseLetterVO apply(CaseLetterRequest.Apply request,RequestContext context);
    /** 同案函件全量校验后原子提交，每封独立通知审核，案件版本只递增一次。 */
    List<CaseLetterVO> applyBatch(CaseLetterRequest.ApplyBatch request,RequestContext context);
    /** 有申请能力的办理人或管理员维护当前租户的本人共用快递地址。 */
    CaseInvoiceAddressVO saveAddress(CaseInvoiceAddressRequest request,RequestContext context);
    /** 查询当前可见案件的函件申请及审核状态。 */
    List<CaseLetterVO> list(String caseId,RequestContext context);
    /** 申请ID按本租户解析后，重新校验所属案件查询范围。 */
    CaseLetterVO detail(String id,RequestContext context);
    /** 风控主管在案件锁和申请版本保护下通过或退回本轮申请。 */
    CaseLetterVO review(CaseLetterRequest.Review request,RequestContext context);
}
