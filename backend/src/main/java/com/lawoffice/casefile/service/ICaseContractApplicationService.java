package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseContractApplicationRequest;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.casefile.vo.CaseContractApplicationVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.vo.FileUploadVO;
import java.util.List;

public interface ICaseContractApplicationService {
    /** 查询本案已审核正式合同模板、当前申请能力与本人申请记录。 */
    CaseContractApplicationVO.Options options(String caseId, RequestContext context);
    /** 当前有申请权限的办理人或管理员新增/更新自己的快递地址。 */
    CaseInvoiceAddressVO saveAddress(CaseInvoiceAddressRequest request, RequestContext context);
    /** 在案件锁与版本号保护下保存获取申请，申请人由当前上下文确定。 */
    CaseContractApplicationVO apply(CaseContractApplicationRequest.Apply request, RequestContext context);
    /** 查询当前可见案件的合同获取申请，包含共享风控审核状态及当前操作能力。 */
    List<CaseContractApplicationVO> list(String caseId, RequestContext context);
    /** 通过申请ID定位本租户申请，再按所属案件重新校验当前查询范围。 */
    CaseContractApplicationVO detail(String applicationId, RequestContext context);
    /** 当前租户风控主管在案件锁与申请版本保护下审核一次获取申请。 */
    CaseContractApplicationVO review(CaseContractApplicationRequest.Review request, RequestContext context);
    /** 下载前校验申请归属、原合同状态、文件关联和当前案件访问范围。 */
    FileUploadVO requireDownload(String applicationId, RequestContext context);
}
