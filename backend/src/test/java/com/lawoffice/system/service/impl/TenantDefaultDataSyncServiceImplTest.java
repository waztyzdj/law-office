package com.lawoffice.system.service.impl;

import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.home.entity.WorkbenchCard;
import com.lawoffice.home.mapper.WorkbenchCardMapper;
import com.lawoffice.system.mapper.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantDefaultDataSyncServiceImplTest {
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
            mock(TenantMapper.class), dicts, mock(SysDictItemMapper.class), categories, cards);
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
