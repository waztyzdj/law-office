package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseFinanceRequest;
import com.lawoffice.casefile.vo.CaseFinanceDetailVO;
import com.lawoffice.framework.dto.RequestContext;

/** 案件收支申请、财务主管审核及退款完成登记。 */
public interface ICaseFinanceService {
    /** 在案件可见范围内查询汇总、已审核交易、发票及待审交易，待审金额不计入汇总。 */
    CaseFinanceDetailVO detail(String caseId,RequestContext context);

    /** 案件办理人员提交收费、退款、退票或退票退费，创建财务主管共享待办。 */
    CaseFinanceDetailVO submitTransaction(CaseFinanceRequest.SubmitTransaction request,RequestContext context);

    /** 当前租户财务主管更正本案尚未开票的收支明细，已开票明细禁止编辑。 */
    CaseFinanceDetailVO updateTransaction(CaseFinanceRequest.UpdateTransaction request,RequestContext context);

    /** 当前租户财务主管删除本案尚未开票的收支明细，并保留删除审计。 */
    CaseFinanceDetailVO deleteTransaction(CaseFinanceRequest.DeleteTransaction request,RequestContext context);

    /** 当前租户财务主管审核待办，审核拒绝时必须填写原因。 */
    CaseFinanceDetailVO reviewTransaction(CaseFinanceRequest.ReviewTransaction request,RequestContext context);

    /** 兼容旧版确认收款接口，只允许确认收费类型的流水。 */
    CaseFinanceDetailVO confirmReceipt(CaseFinanceRequest.LegacyConfirmReceipt request,RequestContext context);

    /** 兼容旧版审核请求，只允许处理收费流水。 */
    CaseFinanceDetailVO confirmReceipt(CaseFinanceRequest.ConfirmReceipt request,RequestContext context);

    /** 登记已批准退款的实际支付时间，完成后计入累计退款并重算案件财务汇总。 */
    CaseFinanceDetailVO completeTransaction(CaseFinanceRequest.CompleteTransaction request,RequestContext context);

    /** 当前租户财务主管多次登记本案发票分配普通款或预留款支付，金额不得超过对应未付余额。 */
    CaseFinanceDetailVO completeReservePayment(CaseFinanceRequest.CompleteReservePayment request,RequestContext context);

}
