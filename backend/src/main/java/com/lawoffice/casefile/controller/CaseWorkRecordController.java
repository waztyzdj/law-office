package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.req.CaseWorkRecordRequest;
import com.lawoffice.casefile.service.ICaseWorkRecordService;
import com.lawoffice.casefile.vo.CaseWorkRecordVO;
import com.lawoffice.framework.result.BaseResult;
import com.lawoffice.framework.util.RequestContextUtils;
import com.lawoffice.system.annotation.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/case/work-record")
@Tag(name = "案件办案记录")
@RequiredArgsConstructor
public class CaseWorkRecordController {
    private final ICaseWorkRecordService records;

    @PostMapping("/list")
    @RequiresPermission(value = {CaseRules.VIEW, CaseRules.EDIT}, logical = RequiresPermission.Logical.OR)
    @Operation(summary = "查询案件办案记录及当前用户维护能力")
    public BaseResult<CaseWorkRecordVO.Detail> list(@Valid @RequestBody CaseRequest.Id request, HttpServletRequest http) {
        return BaseResult.success(records.listForCase(request.id(), RequestContextUtils.buildContext(http)));
    }

    @PostMapping(path = "/save", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary = "保存本人办案记录并上传可选材料", description = "data为JSON请求部分，files为重复文件部分；新文件和记录同次保存")
    public BaseResult<CaseWorkRecordVO> save(@Valid @RequestPart("data") CaseWorkRecordRequest.Save request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files, HttpServletRequest http) {
        return BaseResult.success(records.saveRecord(request, files, RequestContextUtils.buildContext(http)));
    }

    @PostMapping("/delete")
    @RequiresPermission(CaseRules.EDIT)
    @Operation(summary = "按版本删除本人办案记录并解绑材料")
    public BaseResult<Void> delete(@Valid @RequestBody CaseWorkRecordRequest.Delete request, HttpServletRequest http) {
        records.deleteRecord(request, RequestContextUtils.buildContext(http));
        return BaseResult.success();
    }
}
