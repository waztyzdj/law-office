package com.lawoffice.system.entity;

import com.alibaba.excel.annotation.ExcelProperty;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lawoffice.framework.entity.BaseTenantEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_config")
@Schema(description = "租户配置项")
public class SysConfig extends BaseTenantEntity {
    @ExcelProperty("配置项编码")
    private String configCode;
    @ExcelProperty("配置项名称")
    private String configName;
    @ExcelProperty("配置项值")
    private String configValue;
}
