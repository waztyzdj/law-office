package com.lawoffice.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lawoffice.framework.dto.BaseDTO;
import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.system.constant.SystemConfigCodes;
import com.lawoffice.system.entity.SysConfig;
import com.lawoffice.system.mapper.SysConfigMapper;
import com.lawoffice.system.service.ISysConfigService;
import com.lawoffice.system.service.ITenantDefaultDataSyncService;
import com.lawoffice.system.vo.SysConfigVO;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;

@Service
public class SysConfigServiceImpl extends BaseServiceImpl<SysConfigMapper, SysConfig, SysConfigVO>
        implements ISysConfigService {
    private final ITenantDefaultDataSyncService defaultData;

    public SysConfigServiceImpl(ITenantDefaultDataSyncService defaultData) {
        this.defaultData = defaultData;
    }

    @Override
    public BigDecimal getRetentionRatio(String tenantId) {
        if (!StringUtils.hasText(tenantId)) throw new IllegalArgumentException("租户不能为空");
        SysConfig config = baseMapper.selectOne(new LambdaQueryWrapper<SysConfig>()
                .eq(SysConfig::getTenantId, tenantId)
                .eq(SysConfig::getConfigCode, SystemConfigCodes.RETENTION_RATIO)
                .eq(SysConfig::getDeleteFlag, 0));
        return config == null ? BigDecimal.ZERO : retentionRatio(config.getConfigValue());
    }

    @Override
    protected void doBeforeSave(BaseDTO<SysConfig> dto) {
        validateConfig(dto.getEntity(), dto.getContext().getTenantId());
    }

    @Override
    protected void doBeforeBatchSave(BaseDTO<SysConfig> dto) {
        // 批量入口同样执行配置校验，避免绕过预留款比例范围和租户内唯一约束。
        java.util.Set<String> codes = new java.util.HashSet<>();
        for (SysConfig config : dto.getEntityList()) {
            validateConfig(config, dto.getContext().getTenantId());
            if (!codes.add(config.getConfigCode().toLowerCase(java.util.Locale.ROOT))) {
                throw new IllegalArgumentException("同一批次配置项编码不能重复");
            }
        }
    }

    @Override
    protected void doAfterSave(BaseDTO<SysConfig> dto, SysConfigVO vo) {
        if (defaultData.isSystemTenantContext()) {
            defaultData.syncDefaultConfigToAllTenants(vo.getId(), dto.getContext().getUsername());
        }
    }

    @Override
    protected void doBeforeImport(java.util.List<SysConfig> configs, BaseDTO<?> dto) {
        java.util.Set<String> codes = new java.util.HashSet<>();
        for (SysConfig config : configs) {
            validateConfig(config, dto.getContext().getTenantId());
            if (!codes.add(config.getConfigCode().toLowerCase(java.util.Locale.ROOT))) {
                throw new IllegalArgumentException("导入的配置项编码不能重复");
            }
        }
    }

    /** 保存前规范化配置内容，按租户检查编码唯一性，并校验内置比例。 */
    private void validateConfig(SysConfig config, String tenantId) {
        if (config == null) throw new IllegalArgumentException("配置项不能为空");
        config.setConfigCode(requiredText(config.getConfigCode(), 100, "配置项编码"));
        config.setConfigName(requiredText(config.getConfigName(), 100, "配置项名称"));
        config.setConfigValue(requiredText(config.getConfigValue(), 2000, "配置项值"));
        config.setTenantId(tenantId);
        if (SystemConfigCodes.RETENTION_RATIO.equalsIgnoreCase(config.getConfigCode())) {
            config.setConfigCode(SystemConfigCodes.RETENTION_RATIO);
            config.setConfigValue(retentionRatio(config.getConfigValue()).stripTrailingZeros().toPlainString());
        }
        if (StringUtils.hasText(config.getId())) {
            SysConfig existing = baseMapper.selectOne(new LambdaQueryWrapper<SysConfig>()
                    .eq(SysConfig::getId, config.getId()).eq(SysConfig::getTenantId, tenantId)
                    .eq(SysConfig::getDeleteFlag, 0));
            if (existing == null) throw new IllegalArgumentException("配置项不存在或无权访问");
        }
        Long duplicates = baseMapper.selectCount(new LambdaQueryWrapper<SysConfig>()
                .eq(SysConfig::getTenantId, tenantId).eq(SysConfig::getConfigCode, config.getConfigCode())
                .ne(StringUtils.hasText(config.getId()), SysConfig::getId, config.getId()));
        if (duplicates != null && duplicates > 0) throw new IllegalArgumentException("当前租户已存在该配置项编码");
    }

    /** 内置比例使用小数表达，禁止配置产生负数或超出应付金额的预留款。 */
    private BigDecimal retentionRatio(String value) {
        try {
            BigDecimal ratio = new BigDecimal(value);
            if (ratio.signum() < 0 || ratio.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException("预留款比例须在0至1之间，例如0.1表示10%");
            }
            if (ratio.stripTrailingZeros().scale() > 8) {
                throw new IllegalArgumentException("预留款比例最多8位小数");
            }
            return ratio;
        } catch (NumberFormatException | NullPointerException exception) {
            throw new IllegalArgumentException("预留款比例须为0至1之间的数值，例如0.1表示10%");
        }
    }

    /** 所有写入路径共用字段长度及空值校验。 */
    private String requiredText(String value, int maxLength, String label) {
        if (!StringUtils.hasText(value)) throw new IllegalArgumentException("请填写" + label);
        String normalized = value.trim();
        if (normalized.length() > maxLength) throw new IllegalArgumentException(label + "最多" + maxLength + "个字符");
        return normalized;
    }
}
