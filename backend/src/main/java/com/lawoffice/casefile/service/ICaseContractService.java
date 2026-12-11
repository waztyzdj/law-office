package com.lawoffice.casefile.service;

import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.req.CaseContractRequest;
import com.lawoffice.casefile.vo.CaseContractDetailVO;
import com.lawoffice.framework.dto.RequestContext;
import org.springframework.web.multipart.MultipartFile;

public interface ICaseContractService {
    /** 查询可见案件的合同文件及当前用户权限；未进入合同阶段时返回空列表且禁止操作。 */
    CaseContractDetailVO detail(String caseId, RequestContext context);

    /** 风控主管上传或替换当前审核轮的正式合同 PDF。 */
    CaseContractDetailVO upload(CaseContractRequest.Upload request, MultipartFile file, RequestContext context);

    /** 为退回或历史已完成成案审核的案件提交新一轮合同审核。 */
    CaseContractDetailVO submit(CaseContractRequest.Submit request, RequestContext context);

    /** 在调用方已锁定案件的事务内开启合同审核轮，写入动作和待办，由调用方持久化案件摘要及版本。 */
    void startReview(CaseRecord row, RequestContext context);

    /** 仅风控主管可在本轮正式合同齐备后通过审核，完成合同阶段并进入结案阶段。 */
    CaseContractDetailVO approve(CaseContractRequest.Approve request, RequestContext context);

    /** 风控主管填写退回原因结束当前待审轮，保留文件历史并允许办理人再次提交审核。 */
    CaseContractDetailVO reject(CaseContractRequest.Reject request, RequestContext context);
}
