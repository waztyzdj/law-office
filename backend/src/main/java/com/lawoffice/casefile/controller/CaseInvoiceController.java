package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.req.CaseInvoiceRequest;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.service.ICaseInvoiceService;
import com.lawoffice.casefile.vo.CaseInvoiceOptionsVO;
import com.lawoffice.casefile.vo.CaseInvoiceVO;
import com.lawoffice.casefile.vo.CaseInvoiceReviewOptionsVO;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.framework.result.BaseResult;
import com.lawoffice.framework.dto.RequestContext;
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
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.beans.PropertyEditorSupport;

@RestController
@RequestMapping("/case/finance/invoice")
@Tag(name="案件发票")
@RequiredArgsConstructor
@Slf4j
public class CaseInvoiceController {
    private static final DateTimeFormatter SPACE_SEPARATED_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ICaseInvoiceService invoices;
    private final ISysFilesService files;

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(LocalDateTime.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String text) {
                if (text == null || text.isBlank()) {
                    setValue(null);
                    return;
                }

                String value = text.trim();
                try {
                    setValue(LocalDateTime.parse(value));
                } catch (DateTimeParseException exception) {
                    setValue(LocalDateTime.parse(value, SPACE_SEPARATED_DATE_TIME));
                }
            }
        });
    }

    @PostMapping("/options")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="查询案件发票申请可选委托人和合同")
    public BaseResult<CaseInvoiceOptionsVO> options(@Valid @RequestBody CaseRequest.Id input,HttpServletRequest request) {
        return BaseResult.success(invoices.options(input.id(),RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/review/options")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="查询财务审核发票时可选合同和未关联收费")
    public BaseResult<CaseInvoiceReviewOptionsVO> reviewOptions(@Valid @RequestBody CaseRequest.Id input,HttpServletRequest request) {
        return BaseResult.success(invoices.reviewOptions(input.id(),RequestContextUtils.buildContext(request)));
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

    @PostMapping(path="/review", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="财务主管审核发票申请并登记开票信息及发票文件")
    public BaseResult<CaseInvoiceVO> review(@Valid @ModelAttribute CaseInvoiceRequest.Review input,
            @RequestPart(value="file",required=false) MultipartFile file,HttpServletRequest request) {
        return BaseResult.success(invoices.review(input,file,RequestContextUtils.buildContext(request)));
    }

    @GetMapping("/download/{id}")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="主办律师或财务主管下载审核通过的电子发票")
    public void download(@PathVariable String id,HttpServletRequest request,HttpServletResponse response) throws IOException {
        RequestContext context=RequestContextUtils.buildContext(request);
        FileUploadVO file=invoices.requireDownload(id,context);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(file.getFileType()!=null && file.getFileType().contains("/")
                ? file.getFileType() : MediaType.APPLICATION_OCTET_STREAM_VALUE);
        response.setHeader("Content-Disposition",HttpDownloadUtils.buildContentDisposition(
                HttpDownloadUtils.resolveDownloadFileName(file.getFileName())));
        response.setHeader("Access-Control-Expose-Headers","Content-Disposition");
        try (InputStream input=files.downloadFileContent(file.getFileId(),context)) {
            input.transferTo(response.getOutputStream());
            response.flushBuffer();
        } catch (IOException exception) {
            log.error("案件电子发票写出失败，invoiceId={}",id,exception);
            throw exception;
        }
    }

    @PostMapping("/issue")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="财务主管登记或更新发票开票信息")
    public BaseResult<CaseInvoiceVO> updateIssueInfo(@Valid @RequestBody CaseInvoiceRequest.IssueInfo input,HttpServletRequest request) {
        return BaseResult.success(invoices.updateIssueInfo(input,null,RequestContextUtils.buildContext(request)));
    }

    @PostMapping(path="/issue", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="财务主管维护开票信息并可重新上传电子发票")
    public BaseResult<CaseInvoiceVO> updateIssueInfoWithFile(@Valid @ModelAttribute CaseInvoiceRequest.IssueInfo input,
            @RequestPart(value="file",required=false) MultipartFile file,HttpServletRequest request) {
        return BaseResult.success(invoices.updateIssueInfo(input,file,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/allocation/confirm")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="案件分配人员确认本人发票分配比例或金额")
    public BaseResult<CaseInvoiceVO> confirmAllocation(@Valid @RequestBody CaseInvoiceRequest.ConfirmAllocation input,HttpServletRequest request) {
        return BaseResult.success(invoices.confirmAllocation(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/allocation/resubmit")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="主办律师调整异议退回的发票分配并重新提交")
    public BaseResult<CaseInvoiceVO> resubmitAllocation(@Valid @RequestBody CaseInvoiceRequest.ResubmitAllocation input,HttpServletRequest request) {
        return BaseResult.success(invoices.resubmitAllocation(input,RequestContextUtils.buildContext(request)));
    }

    @PostMapping("/address/save")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=RequiresPermission.Logical.OR)
    @Operation(summary="保存当前用户快递地址")
    public BaseResult<CaseInvoiceAddressVO> saveAddress(@Valid @RequestBody CaseInvoiceAddressRequest input,HttpServletRequest request) {
        return BaseResult.success(invoices.saveAddress(input,RequestContextUtils.buildContext(request)));
    }
}
