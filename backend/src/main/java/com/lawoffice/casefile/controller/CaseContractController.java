package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.req.CaseContractRequest;
import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.service.ICaseContractService;
import com.lawoffice.casefile.vo.CaseContractDetailVO;
import com.lawoffice.framework.result.BaseResult;
import com.lawoffice.framework.annotation.ModuleInfo;
import com.lawoffice.framework.util.RequestContextUtils;
import com.lawoffice.system.annotation.RequiresPermission;
import com.lawoffice.system.annotation.RequiresPermission.Logical;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/case/contract")
@Tag(name="案件合同审核")
@ModuleInfo(value="case",name="案件管理",description="案件合同文件及风控审核")
@RequiredArgsConstructor
public class CaseContractController {
    private final ICaseContractService contracts;

    @PostMapping("/detail")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="查询案件预审合同、正式合同及可执行动作")
    public BaseResult<CaseContractDetailVO> detail(@Valid @RequestBody CaseRequest.Id request,HttpServletRequest http) {
        return BaseResult.success(contracts.detail(request.id(),RequestContextUtils.buildContext(http)));
    }

    @PostMapping(path="/upload",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="保存预审合同草稿或覆盖当前审核轮正式合同")
    public BaseResult<CaseContractDetailVO> upload(@Valid @ModelAttribute CaseContractRequest.Upload request,
            @RequestPart("file") MultipartFile file,HttpServletRequest http) {
        return BaseResult.success(contracts.upload(request,file,RequestContextUtils.buildContext(http)));
    }

    @PostMapping("/submit")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="将预审合同草稿提交风控审核")
    public BaseResult<CaseContractDetailVO> submit(@Valid @RequestBody CaseContractRequest.Submit request,HttpServletRequest http) {
        return BaseResult.success(contracts.submit(request,RequestContextUtils.buildContext(http)));
    }

    @PostMapping("/approve")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="风控主管确认正式合同并完成合同阶段")
    public BaseResult<CaseContractDetailVO> approve(@Valid @RequestBody CaseContractRequest.Approve request,HttpServletRequest http) {
        return BaseResult.success(contracts.approve(request,RequestContextUtils.buildContext(http)));
    }

    @PostMapping("/reject")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="风控主管填写原因退回当前合同审核")
    public BaseResult<CaseContractDetailVO> reject(@Valid @RequestBody CaseContractRequest.Reject request,HttpServletRequest http) {
        return BaseResult.success(contracts.reject(request,RequestContextUtils.buildContext(http)));
    }
}
