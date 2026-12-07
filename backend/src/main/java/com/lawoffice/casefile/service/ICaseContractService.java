package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseContractRequest;
import com.lawoffice.casefile.vo.CaseContractDetailVO;
import com.lawoffice.framework.dto.RequestContext;
import org.springframework.web.multipart.MultipartFile;

public interface ICaseContractService {
    /** 查询可见案件的合同文件及当前用户权限；未进入合同阶段时返回空列表且禁止操作。 */
    CaseContractDetailVO detail(String caseId, RequestContext context);

    /** 办理人员覆盖未提交预审合同；风控主管上传或覆盖当前待审轮正式合同，保留历史轮次。 */
    CaseContractDetailVO upload(CaseContractRequest.Upload request, MultipartFile file, RequestContext context);

    /** 将有效预审草稿提交为新的合同审核尝试，并向当前租户风控角色发送共享待办。 */
    CaseContractDetailVO submit(CaseContractRequest.Submit request, RequestContext context);

    /** 仅风控主管可在本轮正式合同齐备后通过审核，完成合同阶段并进入结案阶段。 */
    CaseContractDetailVO approve(CaseContractRequest.Approve request, RequestContext context);

    /** 风控主管填写退回原因结束当前待审轮，保留文件历史并允许办理人重传预审后再次提交。 */
    CaseContractDetailVO reject(CaseContractRequest.Reject request, RequestContext context);
}
