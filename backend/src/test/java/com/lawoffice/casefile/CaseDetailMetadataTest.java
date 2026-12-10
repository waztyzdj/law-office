package com.lawoffice.casefile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseCauseMapper;
import com.lawoffice.casefile.mapper.CaseChangeRecordMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseNumberService;
import com.lawoffice.casefile.service.ICaseRelations;
import com.lawoffice.casefile.service.ICasePageService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.impl.CaseManagementImpl;
import com.lawoffice.casefile.vo.CaseRecordVO;
import com.lawoffice.framework.dto.RequestContext;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CaseDetailMetadataTest {
    private final ICaseAccessService access=mock(ICaseAccessService.class);
    private final ICaseRelations relations=mock(ICaseRelations.class);
    private final JdbcTemplate jdbc=mock(JdbcTemplate.class);
    private final CaseManagementImpl service=new CaseManagementImpl(
            mock(CaseRecordMapper.class),mock(CaseCauseMapper.class),mock(ICaseNumberService.class),
            access,relations,mock(CaseChangeRecordMapper.class),new ObjectMapper(),jdbc,mock(ICasePageService.class),
            mock(ICaseReviewAccessService.class));
    private final RequestContext context=RequestContext.builder()
            .tenantId("tenant-a").userId("viewer").username("viewer").build();

    @Test
    void shouldResolveDetailNamesWithinTheVisibleCaseTenant() {
        CaseRecord row=visibleRecord();
        when(jdbc.queryForList(contains("FROM sys_tenant"),eq(String.class),eq("tenant-a")))
                .thenReturn(List.of("测试分所"));
        when(jdbc.queryForList(contains("t.status='1' AND t.delete_flag=0"),eq(String.class),
                eq("tenant-a"),eq("case-creator"))).thenReturn(List.of("录入人姓名"));

        CaseRecordVO result=(CaseRecordVO) service.detail(row.getId(),context).get("record");

        assertEquals("测试分所",result.getTenantName());
        assertEquals("录入人姓名",result.getCreatorName());
        assertEquals("case-creator",result.getCreateBy());
    }

    @Test
    void shouldRetainTheOriginalAccountWhenCreatorMembershipIsMissing() {
        CaseRecord row=visibleRecord();
        when(jdbc.queryForList(contains("FROM sys_tenant"),eq(String.class),eq("tenant-a")))
                .thenReturn(List.of());
        when(jdbc.queryForList(contains("JOIN sys_user_tenant"),eq(String.class),
                eq("tenant-a"),eq("case-creator"))).thenReturn(List.of());

        CaseRecordVO result=(CaseRecordVO) service.detail(row.getId(),context).get("record");

        assertEquals("case-creator",result.getCreatorName());
    }

    @Test
    void shouldCheckCaseAccessBeforeLookingUpNames() {
        when(access.require("invisible-case",context,false,null))
                .thenThrow(new IllegalArgumentException("案件不存在或无权访问"));

        assertThrows(IllegalArgumentException.class,()->service.detail("invisible-case",context));

        verifyNoInteractions(jdbc,relations);
    }

    private CaseRecord visibleRecord() {
        CaseRecord row=new CaseRecord();
        row.setId("case-a");
        row.setTenantId("tenant-a");
        row.setCreateBy("case-creator");
        when(access.require(row.getId(),context,false,null)).thenReturn(row);
        when(relations.read(row)).thenReturn(Map.of("members",List.of(),"parties",List.of()));
        return row;
    }
}
