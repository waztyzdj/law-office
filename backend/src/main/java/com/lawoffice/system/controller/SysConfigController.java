package com.lawoffice.system.controller;

import com.lawoffice.framework.annotation.ModuleInfo;
import com.lawoffice.framework.controller.BaseController;
import com.lawoffice.system.entity.SysConfig;
import com.lawoffice.system.req.SysConfigReq;
import com.lawoffice.system.service.ISysConfigService;
import com.lawoffice.system.vo.SysConfigVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/config")
@Tag(name = "配置项管理", description = "按租户维护系统配置项")
@ModuleInfo(value = "config", name = "配置项管理", description = "按租户维护系统配置项")
public class SysConfigController extends BaseController<ISysConfigService, SysConfig, SysConfigVO, SysConfigReq> {
    public SysConfigController(ISysConfigService service) {
        this.baseService = service;
    }
}
