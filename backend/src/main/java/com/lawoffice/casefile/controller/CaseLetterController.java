package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.req.CaseLetterRequest;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.service.ICaseLetterService;
import com.lawoffice.casefile.vo.CaseLetterVO;
import com.lawoffice.framework.annotation.ModuleInfo;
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
@RequestMapping("/case/letter")
@Tag(name="案件函件申请")
@ModuleInfo(value="case",name="案件管理",description="函件申请及风控审核")
@RequiredArgsConstructor
public class CaseLetterController {
    private final ICaseLetterService letters;

    @PostMapping("/options")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="查询函件申请案件信息和当前申请能力")
    public BaseResult<CaseLetterVO.Options> options(@Valid @RequestBody CaseRequest.Id request,HttpServletRequest httpRequest) {
        return BaseResult.success(letters.options(request.id(),RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/apply")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="提交函件申请并生成共享风控待办")
    public BaseResult<CaseLetterVO> apply(@Valid @RequestBody CaseLetterRequest.Apply request,HttpServletRequest httpRequest) {
        return BaseResult.success(letters.apply(request,RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/applyBatch")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="一次提交同案多封函件，每封独立生成共享风控待办")
    public BaseResult<List<CaseLetterVO>> applyBatch(@Valid @RequestBody CaseLetterRequest.ApplyBatch request,HttpServletRequest httpRequest) {
        return BaseResult.success(letters.applyBatch(request,RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/address/save")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="保存当前用户函件快递地址，复用合同与发票地址簿")
    public BaseResult<CaseInvoiceAddressVO> saveAddress(@Valid @RequestBody CaseInvoiceAddressRequest request,HttpServletRequest httpRequest) {
        return BaseResult.success(letters.saveAddress(request,RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/list")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="查询本案函件申请及审核状态")
    public BaseResult<List<CaseLetterVO>> list(@Valid @RequestBody CaseLetterRequest.ListQuery request,HttpServletRequest httpRequest) {
        return BaseResult.success(letters.list(request.caseId(),RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/detail")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="查询函件申请和当前审核能力")
    public BaseResult<CaseLetterVO> detail(@Valid @RequestBody CaseRequest.Id request,HttpServletRequest httpRequest) {
        return BaseResult.success(letters.detail(request.id(),RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/review")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="风控主管审核函件申请")
    public BaseResult<CaseLetterVO> review(@Valid @RequestBody CaseLetterRequest.Review request,HttpServletRequest httpRequest) {
        return BaseResult.success(letters.review(request,RequestContextUtils.buildContext(httpRequest)));
    }
}
