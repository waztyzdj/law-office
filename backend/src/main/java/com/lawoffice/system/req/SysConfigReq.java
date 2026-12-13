package com.lawoffice.system.req;

import com.lawoffice.framework.req.BaseReq;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class SysConfigReq extends BaseReq {
    @NotBlank(message = "请填写配置项编码")
    @Size(max = 100, message = "配置项编码最多100个字符")
    private String configCode;
    @NotBlank(message = "请填写配置项名称")
    @Size(max = 100, message = "配置项名称最多100个字符")
    private String configName;
    @NotBlank(message = "请填写配置项值")
    @Size(max = 2000, message = "配置项值最多2000个字符")
    private String configValue;
}
