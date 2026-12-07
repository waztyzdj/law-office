package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.req.CaseContractApplicationRequest;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.service.ICaseContractApplicationService;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.casefile.vo.CaseContractApplicationVO;
import com.lawoffice.framework.annotation.ModuleInfo;
import com.lawoffice.framework.result.BaseResult;
import com.lawoffice.framework.util.RequestContextUtils;
import com.lawoffice.system.annotation.RequiresPermission;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.vo.FileUploadVO;
import com.lawoffice.util.HttpDownloadUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/case/contract/application")
@Tag(name = "案件合同获取申请")
@ModuleInfo(value = "case", name = "案件管理", description = "已审核合同的受控获取申请")
@RequiredArgsConstructor
@Slf4j
public class CaseContractApplicationController {
    private final ICaseContractApplicationService applications;
    private final ISysFilesService files;

    @PostMapping("/options")
    @RequiresPermission(value = {CaseRules.VIEW, CaseRules.EDIT}, logical = RequiresPermission.Logical.OR)
    @Operation(summary = "查询本案已审核合同和当前用户的获取申请")
    public BaseResult<CaseContractApplicationVO.Options> options(
            @Valid @RequestBody CaseRequest.Id request, HttpServletRequest httpRequest) {
        return BaseResult.success(applications.options(request.id(), RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/apply")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary = "提交已审核合同获取申请")
    public BaseResult<CaseContractApplicationVO> apply(
            @Valid @RequestBody CaseContractApplicationRequest.Apply request, HttpServletRequest httpRequest) {
        return BaseResult.success(applications.apply(request, RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/list")
    @RequiresPermission(value = {CaseRules.VIEW, CaseRules.EDIT}, logical = RequiresPermission.Logical.OR)
    @Operation(summary = "查询本案合同获取申请与审核状态")
    public BaseResult<List<CaseContractApplicationVO>> list(
            @Valid @RequestBody CaseContractApplicationRequest.ListQuery request, HttpServletRequest httpRequest) {
        return BaseResult.success(applications.list(request.caseId(), RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/detail")
    @RequiresPermission(value = {CaseRules.VIEW, CaseRules.EDIT}, logical = RequiresPermission.Logical.OR)
    @Operation(summary = "查询合同获取申请及当前审核能力")
    public BaseResult<CaseContractApplicationVO> detail(
            @Valid @RequestBody CaseRequest.Id request, HttpServletRequest httpRequest) {
        return BaseResult.success(applications.detail(request.id(), RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/review")
    @RequiresPermission(value = {CaseRules.VIEW, CaseRules.EDIT}, logical = RequiresPermission.Logical.OR)
    @Operation(summary = "风控主管审核合同获取申请")
    public BaseResult<CaseContractApplicationVO> review(
            @Valid @RequestBody CaseContractApplicationRequest.Review request, HttpServletRequest httpRequest) {
        return BaseResult.success(applications.review(request, RequestContextUtils.buildContext(httpRequest)));
    }

    @PostMapping("/address/save")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary = "保存当前用户合同快递地址")
    public BaseResult<CaseInvoiceAddressVO> saveAddress(
            @Valid @RequestBody CaseInvoiceAddressRequest request, HttpServletRequest httpRequest) {
        return BaseResult.success(applications.saveAddress(request, RequestContextUtils.buildContext(httpRequest)));
    }

    @GetMapping("/download/{applicationId}")
    @RequiresPermission(value = {CaseRules.VIEW, CaseRules.EDIT}, logical = RequiresPermission.Logical.OR)
    @Operation(summary = "按本人有效申请获取已审核合同文件",
            description = "资源型下载接口；服务端重新校验申请人、案件权限、合同审核状态及文件关联后返回文件流")
    public void download(@PathVariable String applicationId, HttpServletRequest httpRequest,
                         HttpServletResponse response) throws IOException {
        FileUploadVO file = applications.requireDownload(applicationId, RequestContextUtils.buildContext(httpRequest));
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(file.getFileType() != null && file.getFileType().contains("/")
                ? file.getFileType() : MediaType.APPLICATION_OCTET_STREAM_VALUE);
        response.setHeader("Content-Disposition", HttpDownloadUtils.buildContentDisposition(
                HttpDownloadUtils.resolveDownloadFileName(file.getFileName())));
        response.setHeader("Access-Control-Expose-Headers", "Content-Disposition");
        try (InputStream input = files.downloadFileContent(file.getFileId(), RequestContextUtils.buildContext(httpRequest))) {
            input.transferTo(response.getOutputStream());
            response.flushBuffer();
        } catch (IOException exception) {
            log.error("案件合同申请文件写出失败，applicationId={}", applicationId, exception);
            throw exception;
        }
    }
}
