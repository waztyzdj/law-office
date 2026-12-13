package com.lawoffice.system.service.impl;

import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.home.entity.WorkbenchCard;
import com.lawoffice.home.mapper.WorkbenchCardMapper;
import com.lawoffice.system.mapper.*;
import com.lawoffice.system.entity.SysConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantDefaultDataSyncServiceImplTest {
    @Test
    void shouldCopyConfigsFromDefaultTenantAndKeepCustomValuesAndContext() {
        SysConfigMapper configs = mock(SysConfigMapper.class);
        SysConfig source = new SysConfig();
        source.setId("source-config");
        source.setConfigCode("RetentionRatio");
        source.setConfigName("预留款比例");
        source.setConfigValue("0");
        source.setDeleteFlag(0);
        when(configs.selectList(any())).thenReturn(List.of(source));
        TenantDefaultDataSyncServiceImpl service = new TenantDefaultDataSyncServiceImpl(
                mock(TenantMapper.class), mock(SysDictMapper.class), mock(SysDictItemMapper.class),
                mock(SysCategoryMapper.class), mock(WorkbenchCardMapper.class), configs);
        TenantContextHolder.setCurrentTenantId("original");
        try {
            service.syncDefaultDataToTenant("tenant-new", "operator");
            ArgumentCaptor<SysConfig> saved = ArgumentCaptor.forClass(SysConfig.class);
            verify(configs).insert(saved.capture());
            assertEquals("tenant-new", saved.getValue().getTenantId());
            assertEquals("RetentionRatio", saved.getValue().getConfigCode());
            assertEquals("0", saved.getValue().getConfigValue());
            assertNotEquals(source.getId(), saved.getValue().getId());
            assertEquals("operator", saved.getValue().getCreateBy());
            assertEquals("original", TenantContextHolder.getCurrentTenantId());
            SysConfig existing = saved.getValue();
            existing.setConfigValue("0.2");
            when(configs.selectOne(any())).thenReturn(existing);
            service.syncDefaultDataToTenant("tenant-new", "operator");
            verify(configs, times(1)).insert(any(SysConfig.class));
            verify(configs, never()).updateById(any(SysConfig.class));
            assertEquals("0.2", existing.getConfigValue());

            existing.setDeleteFlag(1);
            service.syncDefaultDataToTenant("tenant-new", "operator");
            ArgumentCaptor<SysConfig> restored = ArgumentCaptor.forClass(SysConfig.class);
            verify(configs).updateById(restored.capture());
            assertEquals(0, restored.getValue().getDeleteFlag());
            assertEquals("0", restored.getValue().getConfigValue());
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void shouldCopyMissingCardsAndPreserveDeletedOrDisabledCardsAndContext() {
        WorkbenchCardMapper cards = mock(WorkbenchCardMapper.class);
        SysDictMapper dicts = mock(SysDictMapper.class);
        SysCategoryMapper categories = mock(SysCategoryMapper.class);
        when(dicts.selectList(any())).thenReturn(List.of());
        when(categories.selectList(any())).thenReturn(List.of());
        WorkbenchCard source = card("todo", 0, "enabled");
        source.setId("source-id");
        source.setCardName("待办");
        source.setComponentKey("WorkbenchTodoCard");
        source.setPermissionCode("home:card:todo");
        source.setDefaultVisible(1);
        source.setDefaultSize("large");
        source.setConfigJson("{}");
        when(cards.selectList(any())).thenAnswer(call ->
            "0".equals(TenantContextHolder.getCurrentTenantId())
                ? List.of(source, card("deleted", 0, "enabled"), card("disabled", 0, "enabled"))
                : List.of(card("deleted", 1, "enabled"), card("disabled", 0, "disabled")));
        TenantDefaultDataSyncServiceImpl service = new TenantDefaultDataSyncServiceImpl(
            mock(TenantMapper.class), dicts, mock(SysDictItemMapper.class), categories, cards, mock(SysConfigMapper.class));
        TenantContextHolder.setCurrentTenantId("original");
        try {
            service.syncDefaultDataToTenant("JINGDE", "operator");
            ArgumentCaptor<WorkbenchCard> saved = ArgumentCaptor.forClass(WorkbenchCard.class);
            verify(cards).insert(saved.capture());
            WorkbenchCard target = saved.getValue();
            assertNotEquals(source.getId(), target.getId());
            assertEquals("JINGDE", target.getTenantId());
            assertEquals(source.getCardName(), target.getCardName());
            assertEquals(source.getPermissionCode(), target.getPermissionCode());
            assertEquals(source.getConfigJson(), target.getConfigJson());
            assertEquals("operator", target.getCreateBy());
            assertEquals(0, target.getDeleteFlag());
            assertEquals("original", TenantContextHolder.getCurrentTenantId());
            when(cards.selectList(any())).thenReturn(List.of(source));
            service.syncDefaultDataToTenant("JINGDE", "operator");
            verify(cards, times(1)).insert(any(WorkbenchCard.class));
        } finally {
            TenantContextHolder.clear();
        }
    }

    private WorkbenchCard card(String code, int deleted, String status) {
        WorkbenchCard card = new WorkbenchCard();
        card.setCardCode(code);
        card.setDeleteFlag(deleted);
        card.setStatus(status);
        return card;
    }
}
