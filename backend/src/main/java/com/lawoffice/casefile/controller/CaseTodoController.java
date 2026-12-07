package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.service.ICaseTodoService;
import com.lawoffice.casefile.vo.CaseTodoVO;
import com.lawoffice.framework.result.BaseResult;
import com.lawoffice.framework.util.RequestContextUtils;
import com.lawoffice.framework.vo.PageVO;
import com.lawoffice.system.annotation.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/case/todo")
@Tag(name = "案件风控待办")
@RequiredArgsConstructor
public class CaseTodoController {
    private final ICaseTodoService todos;

    public record PageRequest(@Min(1) int pageNum,
                              @Min(1) @Max(200) int pageSize,
                              boolean done,
                              Map<String, Object> queryParams) {}

    @PostMapping("/page")
    @RequiresPermission(value = {CaseRules.VIEW, CaseRules.EDIT}, logical = RequiresPermission.Logical.OR)
    @Operation(summary = "分页查询案件风控待办和本人已办")
    public BaseResult<PageVO<CaseTodoVO>> page(@Valid @RequestBody PageRequest req, HttpServletRequest request) {
        return BaseResult.success(todos.page(req.pageNum(), req.pageSize(), req.done(), req.queryParams(),
                RequestContextUtils.buildContext(request)));
    }
}
