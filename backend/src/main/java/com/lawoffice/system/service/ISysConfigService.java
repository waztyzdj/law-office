package com.lawoffice.system.service;

import com.lawoffice.framework.service.IBaseService;
import com.lawoffice.system.entity.SysConfig;
import com.lawoffice.system.vo.SysConfigVO;
import java.math.BigDecimal;

public interface ISysConfigService extends IBaseService<SysConfig, SysConfigVO> {
    /**
     * 读取当前租户的预留款比例，缺失时返回0，值域为0至1。
     * @param tenantId 当前业务租户，与请求上下文保持一致
     * @return 预留款小数比例，例如0.1表示10%
     */
    BigDecimal getRetentionRatio(String tenantId);
}
