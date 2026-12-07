package com.lawoffice.home.service.impl;

import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.home.entity.WorkbenchCard;
import com.lawoffice.home.entity.WorkbenchUserCard;
import com.lawoffice.home.mapper.WorkbenchUserCardMapper;
import com.lawoffice.home.service.IWorkbenchCardService;
import com.lawoffice.system.mapper.PermissionMapper;
import com.lawoffice.system.mapper.UserMapper;
import com.lawoffice.system.service.ITokenService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorkbenchLayoutInheritanceTest {
    @Test void shouldCopySystemLayoutForTenantAdmin() { verifyInheritance(true); }
    @Test void shouldCopyTenantAdminLayoutForMember() { verifyInheritance(false); }

    private void verifyInheritance(boolean admin) {
        WorkbenchUserCardMapper mapper = mock(WorkbenchUserCardMapper.class);
        IWorkbenchCardService cards = mock(IWorkbenchCardService.class);
        UserMapper users = mock(UserMapper.class);
        WorkbenchUserCardServiceImpl service = new WorkbenchUserCardServiceImpl(
                mock(PermissionMapper.class), mock(ITokenService.class), cards,
                mock(WorkbenchCardDataProviderRegistry.class), users);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        RequestContext context = RequestContext.builder().tenantId("JINGDE").userId("current").username("user").build();
        WorkbenchCard card = new WorkbenchCard();
        card.setCardCode("todo"); card.setDefaultSize("medium"); card.setDefaultVisible(1);
        when(cards.listAuthorizedEnabledCards(context)).thenReturn(List.of(card));
        WorkbenchUserCard source = new WorkbenchUserCard();
        source.setCardCode("todo"); source.setVisible(0); source.setSize("large");
        source.setGridX(3); source.setGridY(5); source.setGridW(6); source.setGridH(4);
        when(mapper.selectList(any())).thenReturn(List.of(), List.of(), List.of(source));
        when(mapper.listLayoutAdministrators("JINGDE", "ADMIN_JINGDE"))
                .thenReturn(List.of(Map.of("id", admin ? "current" : "tenant-admin")));
        if (admin) {
            when(mapper.listLayoutAdministrators("0", "ADMIN"))
                    .thenReturn(List.of(Map.of("id", "system-admin")));
        }
        TenantContextHolder.setCurrentTenantId("JINGDE");
        try {
            var layout = service.getCurrentLayout(context);
            assertTrue(layout.getCards().isEmpty());
            assertEquals(1, layout.getHiddenCards().size());
            ArgumentCaptor<WorkbenchUserCard> captured = ArgumentCaptor.forClass(WorkbenchUserCard.class);
            verify(mapper).insert(captured.capture());
            WorkbenchUserCard target = captured.getValue();
            assertEquals("current", target.getUserId());
            assertEquals("JINGDE", target.getTenantId());
            assertEquals(3, target.getGridX()); assertEquals(5, target.getGridY());
            assertEquals(6, target.getGridW()); assertEquals(4, target.getGridH());
            assertNotNull(target.getId());
            assertEquals("JINGDE", TenantContextHolder.getCurrentTenantId());
            clearInvocations(mapper, users);
            when(mapper.selectList(any())).thenReturn(List.of(target));
            service.getCurrentLayout(context);
            verify(mapper, never()).insert(any(WorkbenchUserCard.class));
            verifyNoInteractions(users);
        } finally { TenantContextHolder.clear(); }
    }
}
