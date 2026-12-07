package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseTodoMapper;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.impl.CaseTodoServiceImpl;
import com.lawoffice.casefile.vo.CaseTodoVO;
import com.lawoffice.framework.dto.RequestContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CaseTodoServiceTest {
    private final ICaseAccessService access=mock(ICaseAccessService.class);
    private final ICaseReviewAccessService reviewAccess=mock(ICaseReviewAccessService.class);
    private final CaseTodoMapper tasks=mock(CaseTodoMapper.class);
    private final CaseTodoServiceImpl service=new CaseTodoServiceImpl(access,reviewAccess,tasks);
    private final RequestContext context=RequestContext.builder().tenantId("tenant-a").userId("user-a").username("user-a").build();
    private QueryWrapper<CaseRecord> visible;

    @BeforeEach
    void setUp() {
        visible=new QueryWrapper<CaseRecord>().eq("tenant_id","tenant-a").eq("delete_flag",0);
        when(access.visible(context)).thenReturn(visible);
    }

    @Test
    void shouldQueryPersonalAllocationTasksWithoutReviewerRole() {
        when(tasks.countTasks(visible,"tenant-a","user-a",false,false,false,true)).thenReturn(0L);
        Page<CaseTodoVO> page=new Page<>(1,10);page.setTotal(0);page.setRecords(List.of());
        when(tasks.pageTasks(any(),same(visible),eq("tenant-a"),eq("user-a"),eq(false),any(),eq(false),eq(false),eq(true))).thenReturn(page);

        assertEquals(0,service.count(false,context));
        assertTrue(service.page(1,10,false,context).getRecords().isEmpty());

        verify(tasks).countTasks(visible,"tenant-a","user-a",false,false,false,true);
        verify(tasks).pageTasks(any(),same(visible),eq("tenant-a"),eq("user-a"),eq(false),any(),eq(false),eq(false),eq(true));
    }

    @Test
    void shouldCountContractAndIntakeTasksUsingTheVisibleTenantBoundary() {
        when(reviewAccess.isRiskManager(context)).thenReturn(true);
        when(tasks.countTasks(visible,"tenant-a","user-a",false,true,false,true)).thenReturn(2L);

        assertEquals(2,service.count(false,context));
        verify(tasks).countTasks(visible,"tenant-a","user-a",false,true,false,true);
    }

    @Test
    void shouldIncludePendingReceiptsForFinanceManager() {
        when(reviewAccess.isFinanceManager(context)).thenReturn(true);
        when(tasks.countTasks(visible,"tenant-a","user-a",false,false,true,true)).thenReturn(1L);

        assertEquals(1,service.count(false,context));
        verify(tasks).countTasks(visible,"tenant-a","user-a",false,false,true,true);
    }

    @Test
    void shouldKeepBothCompletedStagesAsIndependentDoneEntries() {
        CaseTodoVO intake=new CaseTodoVO();intake.setStageCode("intake");
        CaseTodoVO contract=new CaseTodoVO();contract.setStageCode("contract");
        Page<CaseTodoVO> page=new Page<>(1,10);page.setTotal(2);page.setRecords(List.of(intake,contract));
        when(tasks.pageTasks(any(),same(visible),eq("tenant-a"),eq("user-a"),eq(true),any(),eq(true),eq(true),eq(true))).thenReturn(page);

        var result=service.page(1,10,true,context);

        assertEquals(2,result.getTotal());
        assertEquals(List.of("intake","contract"),result.getRecords().stream().map(CaseTodoVO::getStageCode).toList());
        verifyNoInteractions(reviewAccess);
    }
}
