package com.lawoffice.system.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lawoffice.framework.dto.BaseDTO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.SysConfig;
import com.lawoffice.system.mapper.SysConfigMapper;
import com.lawoffice.system.service.ITenantDefaultDataSyncService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SysConfigServiceImplTest {
    private final SysConfigMapper mapper = mock(SysConfigMapper.class);
    private final SysConfigServiceImpl service = new SysConfigServiceImpl(mock(ITenantDefaultDataSyncService.class));

    SysConfigServiceImplTest() {
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
    }

    @BeforeAll
    static void initializeMetadata() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "config-test");
        assistant.setCurrentNamespace(SysConfigMapper.class.getName());
        TableInfoHelper.initTableInfo(assistant, SysConfig.class);
    }

    @Test
    void shouldDefaultMissingRetentionRatioToZeroWithinRequestedTenant() {
        assertEquals(BigDecimal.ZERO, service.getRetentionRatio("tenant-a"));
        ArgumentCaptor<LambdaQueryWrapper<SysConfig>> query = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(mapper).selectOne(query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(query.getValue().getParamNameValuePairs().containsValue("tenant-a"));
        assertTrue(query.getValue().getParamNameValuePairs().containsValue("RetentionRatio"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "1", "0.1", "0.12345678", "0.100000000"})
    void shouldReadValidRatio(String value) {
        when(mapper.selectOne(any())).thenReturn(config("RetentionRatio", value));
        assertEquals(0, new BigDecimal(value).compareTo(service.getRetentionRatio("tenant-a")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.1", "1.01", "10", "abc", "0.123456789"})
    void shouldRejectInvalidStoredRatio(String value) {
        when(mapper.selectOne(any())).thenReturn(config("RetentionRatio", value));
        assertThrows(IllegalArgumentException.class, () -> service.getRetentionRatio("tenant-a"));
    }

    @Test
    void shouldNormalizeRatioAndForceCurrentTenantOnSave() {
        var entity = config(" retentionratio ", "0.100000000");
        entity.setTenantId("untrusted-tenant");
        service.doBeforeSave(dto(entity));
        assertEquals("RetentionRatio", entity.getConfigCode());
        assertEquals("0.1", entity.getConfigValue());
        assertEquals("tenant-a", entity.getTenantId());
    }

    @Test
    void shouldRejectDuplicateCodeAndCrossTenantEdit() {
        when(mapper.selectCount(any())).thenReturn(1L);
        assertThrows(IllegalArgumentException.class, () -> service.doBeforeSave(dto(config("custom", "value"))));
        var crossTenant = config("custom", "value");
        crossTenant.setId("foreign-record");
        assertThrows(IllegalArgumentException.class, () -> service.doBeforeSave(dto(crossTenant)));
    }

    @Test
    void shouldValidateBatchSaveAndForceTheCurrentTenantForEveryRecord() {
        when(mapper.selectCount(any())).thenReturn(0L);
        var first = config("first", "value");
        var second = config("second", "value");
        first.setTenantId("untrusted-tenant");
        second.setTenantId("untrusted-tenant");
        var batch = new BaseDTO<SysConfig>();
        batch.setEntityList(List.of(first, second));
        batch.setContext(RequestContext.builder().tenantId("tenant-a").username("operator").build());

        service.doBeforeBatchSave(batch);

        assertEquals("tenant-a", first.getTenantId());
        assertEquals("tenant-a", second.getTenantId());
    }

    @Test
    void shouldRejectDuplicateConfigCodesInBatchSaveAndImport() {
        var duplicateBatch = new BaseDTO<SysConfig>();
        duplicateBatch.setEntityList(List.of(config("custom", "one"), config(" CUSTOM ", "two")));
        duplicateBatch.setContext(RequestContext.builder().tenantId("tenant-a").username("operator").build());
        assertThrows(IllegalArgumentException.class, () -> service.doBeforeBatchSave(duplicateBatch));

        var importContext = new BaseDTO<SysConfig>();
        importContext.setContext(RequestContext.builder().tenantId("tenant-a").username("operator").build());
        assertThrows(IllegalArgumentException.class, () -> service.doBeforeImport(
                List.of(config("custom", "one"), config(" CUSTOM ", "two")), importContext));
    }

    @Test
    void shouldValidateImportedValuesAndForceTheCurrentTenant() {
        var imported = config("RetentionRatio", "0.12345678");
        imported.setTenantId("untrusted-tenant");
        var importContext = new BaseDTO<SysConfig>();
        importContext.setContext(RequestContext.builder().tenantId("tenant-a").username("operator").build());

        service.doBeforeImport(List.of(imported), importContext);

        assertEquals("tenant-a", imported.getTenantId());
        assertThrows(IllegalArgumentException.class, () -> service.doBeforeImport(
                List.of(config("RetentionRatio", "1.000000001")), importContext));
    }

    private BaseDTO<SysConfig> dto(SysConfig config) {
        var dto = new BaseDTO<SysConfig>();
        dto.setEntity(config);
        dto.setContext(RequestContext.builder().tenantId("tenant-a").username("operator").build());
        return dto;
    }

    private SysConfig config(String code, String value) {
        var config = new SysConfig();
        config.setConfigCode(code);
        config.setConfigName("预留款比例");
        config.setConfigValue(value);
        config.setDeleteFlag(0);
        return config;
    }
}
