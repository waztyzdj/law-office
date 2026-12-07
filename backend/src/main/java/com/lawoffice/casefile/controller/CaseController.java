package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.req.CaseRequest.*;
import com.lawoffice.casefile.req.CaseLifecycleRequest;
import com.lawoffice.casefile.vo.CaseLifecycleDetailVO;
import com.lawoffice.casefile.service.*;
import com.lawoffice.framework.annotation.ModuleInfo;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.framework.result.BaseResult;
import com.lawoffice.framework.util.RequestContextUtils;
import com.lawoffice.system.annotation.RequiresPermission;
import com.lawoffice.system.annotation.RequiresPermission.Logical;
import com.lawoffice.system.req.FileUploadReq;
import com.lawoffice.system.vo.FileUploadVO;
import com.lawoffice.util.HttpDownloadUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/case")
@Tag(name="案件管理")
@ModuleInfo(value="case",name="案件管理",description="案件、当事人和收案资料")
@RequiredArgsConstructor
public class CaseController {
    private final ICaseManagement cases;
    private final ICaseFileService caseFiles;
    private final ICasePartyImportService importer;
    private final ICaseIntakeService intake;
    private final ICaseLifecycleService lifecycle;

    @PostMapping("/page")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="分页查询案件")
    public BaseResult<?> page(@Valid @RequestBody Page req,HttpServletRequest request) {
        return BaseResult.success(cases.page(req,context(request)));
    }

    @PostMapping("/detail")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="查询案件详情及参与人、当事人")
    public BaseResult<?> detail(@Valid @RequestBody Id req,HttpServletRequest request) {
        return BaseResult.success(cases.detail(req.id(),context(request)));
    }

    @PostMapping("/save")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="创建或保存案件草稿")
    public BaseResult<?> save(@Valid @RequestBody Draft req,HttpServletRequest request) {
        return BaseResult.success(cases.save(req,context(request)));
    }

    @PostMapping("/delete")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="删除案件草稿")
    public BaseResult<Void> delete(@Valid @RequestBody Change req,HttpServletRequest request) {
        cases.delete(req,context(request)); return BaseResult.success();
    }

    @PostMapping("/members/change")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="受控变更办理中案件参与人员")
    public BaseResult<Void> changeMembers(@Valid @RequestBody Members req,HttpServletRequest request) {
        cases.changeMembers(req,context(request)); return BaseResult.success();
    }

    @PostMapping("/history")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="查看案件变更历史")
    public BaseResult<?> history(@Valid @RequestBody Id req,HttpServletRequest request) {
        return BaseResult.success(cases.history(req.id(),context(request)));
    }

    @PostMapping("/intake/detail")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="查询案件收案资料")
    public BaseResult<?> intakeDetail(@Valid @RequestBody Id req,HttpServletRequest request) {
        return BaseResult.success(intake.detail(req.id(),context(request)));
    }

    @PostMapping("/intake/save")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="保存案件收案资料并保留草稿状态")
    public BaseResult<?> saveIntake(@Valid @RequestBody com.lawoffice.casefile.req.CaseIntakeRequest.Save req,
                                    HttpServletRequest request) {
        return BaseResult.success(intake.save(req,context(request)));
    }

    @PostMapping("/lifecycle/detail")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="查询案件四阶段状态和可执行动作")
    public BaseResult<CaseLifecycleDetailVO> lifecycleDetail(@Valid @RequestBody CaseLifecycleRequest.Id req,
                                                              HttpServletRequest request) {
        return BaseResult.success(lifecycle.detail(req.id(), context(request)));
    }

    @PostMapping("/lifecycle/action")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="执行案件阶段动作")
    public BaseResult<CaseLifecycleDetailVO> lifecycleAction(
            @Valid @RequestBody CaseLifecycleRequest.Action req, HttpServletRequest request) {
        return BaseResult.success(lifecycle.action(req, context(request)));
    }

    @PostMapping("/lifecycle/review")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="风控主管审核案件收案")
    public BaseResult<CaseLifecycleDetailVO> reviewIntake(
            @Valid @RequestBody CaseLifecycleRequest.Review req, HttpServletRequest request) {
        return BaseResult.success(lifecycle.review(req, context(request)));
    }

    @PostMapping("/closure/review")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="风控主管审核已提交的案件结案资料")
    public BaseResult<CaseLifecycleDetailVO> reviewClosure(
            @Valid @RequestBody CaseLifecycleRequest.Review req,HttpServletRequest request) {
        return BaseResult.success(lifecycle.reviewClosure(req,context(request)));
    }

    @PostMapping("/opinion/save")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="主管保存案件风控或财务意见")
    public BaseResult<CaseLifecycleDetailVO> saveOpinion(
            @Valid @RequestBody CaseLifecycleRequest.OpinionSave req, HttpServletRequest request) {
        return BaseResult.success(lifecycle.saveOpinion(req, context(request)));
    }

    @PostMapping("/closure/insight/save")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="结案提交前保存可选律师心得，支持清空")
    public BaseResult<CaseLifecycleDetailVO> saveInsight(
            @Valid @RequestBody CaseLifecycleRequest.InsightSave req,HttpServletRequest request) {
        return BaseResult.success(lifecycle.saveInsight(req,context(request)));
    }

    @PostMapping(path="/file/upload",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="上传案件附件")
    public BaseResult<FileUploadVO> upload(@RequestParam String caseId,@RequestPart("file") MultipartFile file,
            @Valid @ModelAttribute FileUploadReq req,HttpServletRequest request) {
        return BaseResult.success(caseFiles.upload(caseId,file,req,context(request)));
    }

    @PostMapping("/file/list")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="查询案件附件")
    public BaseResult<?> files(@Valid @RequestBody Id req,HttpServletRequest request) {
        return BaseResult.success(caseFiles.list(req.id(),context(request)));
    }

    @PostMapping("/file/unbind")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="移除案件附件关系")
    public BaseResult<Void> unbind(@Valid @RequestBody Id req,HttpServletRequest request) {
        caseFiles.unbind(req.id(),context(request)); return BaseResult.success();
    }

    @GetMapping("/file/download/{fileId}")
    @RequiresPermission(value={CaseRules.VIEW,CaseRules.EDIT},logical=Logical.OR)
    @Operation(summary="下载案件附件",description="资源型文件下载接口，先校验案件参与权限再返回文件流")
    public void download(@PathVariable String fileId,HttpServletRequest request,HttpServletResponse response) throws IOException {
        FileUploadVO file=caseFiles.requireFile(fileId,context(request));
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(file.getFileType()!=null && file.getFileType().contains("/")
                ?file.getFileType():"application/octet-stream");
        response.setHeader("Content-Disposition",HttpDownloadUtils.buildContentDisposition(
                HttpDownloadUtils.resolveDownloadFileName(file.getFileName())));
        response.setHeader("Access-Control-Expose-Headers","Content-Disposition");
        try(var input=caseFiles.download(fileId,context(request));var output=response.getOutputStream()) {
            input.transferTo(output);output.flush();
        }
    }

    @PostMapping(path="/parties/import",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="批量导入案件当事人")
    public BaseResult<Void> importParties(@RequestParam String caseId,@RequestParam Long revision,
            @RequestPart("file") MultipartFile file,HttpServletRequest request) {
        importer.importFile(caseId,revision,file,context(request));return BaseResult.success();
    }

    @GetMapping("/parties/template")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary="下载案件当事人导入模板",description="静态Excel模板不含案件敏感数据")
    public void template(HttpServletResponse response) throws IOException { importer.downloadTemplate(response); }

    private RequestContext context(HttpServletRequest request) {
        return RequestContextUtils.buildContext(request);
    }
}

