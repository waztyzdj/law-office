package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.req.CaseInvoiceRequest;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.service.ICaseInvoiceService;
import com.lawoffice.casefile.vo.CaseInvoiceOptionsVO;
import com.lawoffice.casefile.vo.CaseInvoiceVO;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.framework.result.BaseResult;
import com.lawoffice.framework.util.RequestContextUtils;
import com.lawoffice.system.annotation.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/case/finance/invoice")
@Tag(name="案件发票")
@RequiredArgsConstructor
public class CaseInvoiceController {
    private final ICaseInvoiceService invoices;

    @PostMapping("/options")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="查询案件发票申请可选委托人和合同")
    public BaseResult<CaseInvoiceOptionsVO> options(@Valid @RequestBody CaseRequest.Id input,HttpServletRequest request) {
        return BaseResult.success(invoices.options(input.id(),RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/apply")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="提交案件发票申请")
    public BaseResult<CaseInvoiceVO> apply(@Valid @RequestBody CaseInvoiceRequest.Apply input,HttpServletRequest request) {
        return BaseResult.success(invoices.apply(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/list")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="查询案件发票申请记录")
    public BaseResult<List<CaseInvoiceVO>> list(@Valid @RequestBody CaseRequest.Id input,HttpServletRequest request) {
        return BaseResult.success(invoices.list(input.id(),RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/detail")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="查看单笔案件发票申请详情及审核能力")
    public BaseResult<CaseInvoiceVO> detail(@Valid @RequestBody CaseRequest.Id input,HttpServletRequest request) {
        return BaseResult.success(invoices.detail(input.id(),RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/review")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="财务主管审核发票申请并登记开票信息")
    public BaseResult<CaseInvoiceVO> review(@Valid @RequestBody CaseInvoiceRequest.Review input,HttpServletRequest request) {
        return BaseResult.success(invoices.review(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/issue")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="财务主管登记或更新发票开票信息")
    public BaseResult<CaseInvoiceVO> updateIssueInfo(@Valid @RequestBody CaseInvoiceRequest.IssueInfo input,HttpServletRequest request) {
        return BaseResult.success(invoices.updateIssueInfo(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/allocation/confirm")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="案件分配人员确认本人发票分配比例或金额")
    public BaseResult<CaseInvoiceVO> confirmAllocation(@Valid @RequestBody CaseInvoiceRequest.ConfirmAllocation input,HttpServletRequest request) {
        return BaseResult.success(invoices.confirmAllocation(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/address/save")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="保存当前用户快递地址")
    public BaseResult<CaseInvoiceAddressVO> saveAddress(@Valid @RequestBody CaseInvoiceAddressRequest input,HttpServletRequest request) {
        return BaseResult.success(invoices.saveAddress(input,RequestContextUtils.buildContext(request)));
    }
}
