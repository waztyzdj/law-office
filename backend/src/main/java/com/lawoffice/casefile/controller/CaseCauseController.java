package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.req.CaseRequest.*;
import com.lawoffice.casefile.service.ICaseCauseManagement;
import com.lawoffice.framework.annotation.ModuleInfo;
import com.lawoffice.framework.dto.RequestContext;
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
@RequestMapping("/case/cause")
@Tag(name="案件案由与项目类型")
@ModuleInfo(value="case",name="案件案由与项目类型管理")
@RequiredArgsConstructor
public class CaseCauseController {
    private final ICaseCauseManagement management;

    @PostMapping("/list")
    @RequiresPermission(value={CaseRules.VIEW, CaseRules.EDIT, CaseRules.CAUSE_VIEW, CaseRules.CAUSE_EDIT,
            CaseRules.PROJECT_TYPE_VIEW, CaseRules.PROJECT_TYPE_EDIT}, logical=RequiresPermission.Logical.OR)
    @Operation(summary="查询案由或非诉项目类型树")
    public BaseResult<?> list(@RequestBody(required=false) MapRequest req,HttpServletRequest request) {
        return BaseResult.success(management.list(req==null?null:req.category(),context(request)));
    }

    @PostMapping("/save")
    @RequiresPermission(value={CaseRules.CAUSE_EDIT, CaseRules.PROJECT_TYPE_EDIT}, logical=RequiresPermission.Logical.OR)
    @Operation(summary="新增或更新案由节点")
    public BaseResult<?> save(@Valid @RequestBody Cause req,HttpServletRequest request) {
        return BaseResult.success(management.save(req,context(request)));
    }

    @PostMapping("/delete")
    @RequiresPermission(value={CaseRules.CAUSE_EDIT, CaseRules.PROJECT_TYPE_EDIT}, logical=RequiresPermission.Logical.OR)
    @Operation(summary="删除未引用的案由节点")
    public BaseResult<Void> delete(@Valid @RequestBody Id req,HttpServletRequest request) {
        management.delete(req.id(),context(request));return BaseResult.success();
    }

    private RequestContext context(HttpServletRequest req) { return RequestContextUtils.buildContext(req); }
    public record MapRequest(String category) {}
}

