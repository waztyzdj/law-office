package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.constant.CaseFinanceRules;
import com.lawoffice.casefile.req.CaseFinanceRequest;
import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.service.ICaseFinanceService;
import com.lawoffice.casefile.vo.CaseFinanceDetailVO;
import com.lawoffice.framework.result.BaseResult;
import com.lawoffice.framework.util.RequestContextUtils;
import com.lawoffice.system.annotation.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/case/finance")
@Tag(name="案件财务")
@RequiredArgsConstructor
public class CaseFinanceController {
    private final ICaseFinanceService finance;

    @PostMapping("/detail")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="查询案件财务信息与收支明细")
    public BaseResult<CaseFinanceDetailVO> detail(@Valid @RequestBody CaseRequest.Id input,HttpServletRequest request) {
        return BaseResult.success(finance.detail(input.id(),RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/transaction/submit")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="保存案件收支明细并即时更新财务汇总")
    public BaseResult<CaseFinanceDetailVO> submit(@Valid @RequestBody CaseFinanceRequest.SubmitTransaction input,HttpServletRequest request) {
        return BaseResult.success(finance.submitTransaction(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/transaction/update")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="财务主管更正已保存的收支明细")
    public BaseResult<CaseFinanceDetailVO> updateTransaction(@Valid @RequestBody CaseFinanceRequest.UpdateTransaction input,HttpServletRequest request) {
        return BaseResult.success(finance.updateTransaction(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/transaction/delete")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="财务主管删除案件收支明细")
    public BaseResult<CaseFinanceDetailVO> deleteTransaction(@Valid @RequestBody CaseFinanceRequest.DeleteTransaction input,HttpServletRequest request) {
        return BaseResult.success(finance.deleteTransaction(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/receipt/submit")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="兼容旧版费用收取提交")
    public BaseResult<CaseFinanceDetailVO> submitLegacyReceipt(@Valid @RequestBody CaseFinanceRequest.LegacySubmitReceipt input,HttpServletRequest request) {
        var transaction = new CaseFinanceRequest.SubmitTransaction(input.caseId(),input.revision(),CaseFinanceRules.RECEIPT,
                input.amount(),input.feeType(),null,null,null,null,null,null,null,null,0,null,null,null,
                input.idempotencyKey(),input.remark());
        return BaseResult.success(finance.submitTransaction(transaction,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/transaction/review")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="兼容处理历史待审核收支记录")
    public BaseResult<CaseFinanceDetailVO> review(@Valid @RequestBody CaseFinanceRequest.ReviewTransaction input,HttpServletRequest request) {
        return BaseResult.success(finance.reviewTransaction(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/receipt/confirm")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="兼容旧版财务主管确认收款")
    public BaseResult<CaseFinanceDetailVO> confirmLegacyReceipt(@Valid @RequestBody CaseFinanceRequest.LegacyConfirmReceipt input,HttpServletRequest request) {
        return BaseResult.success(finance.confirmReceipt(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/transaction/complete")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="兼容登记历史待退款记录完成")
    public BaseResult<CaseFinanceDetailVO> complete(@Valid @RequestBody CaseFinanceRequest.CompleteTransaction input,HttpServletRequest request) {
        return BaseResult.success(finance.completeTransaction(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/reserve/complete")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="财务主管登记发票分配普通款或预留款支付")
    public BaseResult<CaseFinanceDetailVO> completeReservePayment(@Valid @RequestBody CaseFinanceRequest.CompleteReservePayment input,HttpServletRequest request) {
        return BaseResult.success(finance.completeReservePayment(input,RequestContextUtils.buildContext(request)));
    }
}
