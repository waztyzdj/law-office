package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseInvoiceRequest;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.casefile.vo.CaseInvoiceOptionsVO;
import com.lawoffice.casefile.vo.CaseInvoiceVO;
import com.lawoffice.casefile.vo.CaseInvoiceReviewOptionsVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.vo.FileUploadVO;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

/** 案件发票申请与案件范围内的委托人证件信息查询。 */
public interface ICaseInvoiceService {
    /** 返回当前案件委托人和有效合同供申请选择；完整证件号仅在此业务授权接口返回。 */
    CaseInvoiceOptionsVO options(String caseId, RequestContext context);

    /** 查询财务审核可选合同及当前案件尚未关联发票的有效收费。 */
    CaseInvoiceReviewOptionsVO reviewOptions(String invoiceId, RequestContext context);

    /** 校验办理权限并保存发票申请及其业务动作。 */
    CaseInvoiceVO apply(CaseInvoiceRequest.Apply request, RequestContext context);

    /** 查询当前案件有效发票申请。 */
    List<CaseInvoiceVO> list(String caseId, RequestContext context);

    /** 在当前租户案件可见范围内查看单笔申请，审核能力由有效财务主管角色及状态确定。 */
    CaseInvoiceVO detail(String id, RequestContext context);

    /** 财务主管在案件锁和申请自身版本号保护下审核待审申请；通过时必填开票资料并原子登记，退回原因必填。 */
    CaseInvoiceVO review(CaseInvoiceRequest.Review request, MultipartFile invoiceFile, RequestContext context);

    /** 仅向案件主办律师和财务主管提供审核通过后的电子发票文件。 */
    FileUploadVO requireDownload(String id, RequestContext context);

    /** 财务主管按申请版本维护开票信息。提供文件时同步更新电子发票，省略文件时保留原关联。 */
    CaseInvoiceVO updateIssueInfo(CaseInvoiceRequest.IssueInfo request, MultipartFile invoiceFile, RequestContext context);

    /** 案件分配人员仅确认自己的发票分配快照，确认结果及通知动作独立留痕。 */
    CaseInvoiceVO confirmAllocation(CaseInvoiceRequest.ConfirmAllocation request, RequestContext context);

    /** 仅主办律师可按发票版本重新提交分配异议退回的申请，原分配留痕并重新确认。 */
    CaseInvoiceVO resubmitAllocation(CaseInvoiceRequest.ResubmitAllocation request, RequestContext context);

    /** 当前用户新增或更新自己的快递地址；默认地址仅在当前租户用户范围内生效。 */
    CaseInvoiceAddressVO saveAddress(CaseInvoiceAddressRequest request, RequestContext context);
}
