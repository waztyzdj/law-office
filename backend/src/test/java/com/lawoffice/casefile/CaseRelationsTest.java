package com.lawoffice.casefile;

import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.service.impl.CaseRelationsImpl;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class CaseRelationsTest {
    @Test
    void shouldReportOnlyMissingRoles() {
        assertMissing("criminal", List.of("entrusting", "relative_opponent"), "提交前请添加：犯罪嫌疑人");
        assertMissing("civil", List.of("entrusting"), "提交前请添加：利益相对方");
        assertMissing("civil", List.of("relative_opponent"), "提交前请添加：委托人");
        assertMissing("criminal", List.of(), "提交前请添加：委托人、利益相对方、犯罪嫌疑人");
    }

    @Test
    void shouldRejectSubmissionWithoutExactlyOneValidLeadLawyer() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        CaseRecord row = new CaseRecord();
        row.setTenantId("tenant-a");
        row.setId("case-a");
        row.setCaseType("civil");
        when(jdbc.queryForList(anyString(), eq(String.class), eq("tenant-a"), eq("case-a")))
                .thenReturn(List.of("entrusting", "relative_opponent"));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("tenant-a"), eq("case-a"), eq("lead_lawyer")))
                .thenReturn(0, 2, 1);
        var service = new CaseRelationsImpl(jdbc, null);

        assertThrows(IllegalArgumentException.class, () -> service.requireSubmittable(row));
        assertThrows(IllegalArgumentException.class, () -> service.requireSubmittable(row));
        assertDoesNotThrow(() -> service.requireSubmittable(row));
    }

    private void assertMissing(String type, List<String> roles, String expected) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        CaseRecord row = new CaseRecord();
        row.setTenantId("tenant-a");
        row.setId("case-a");
        row.setCaseType(type);
        when(jdbc.queryForList(anyString(), eq(String.class), eq("tenant-a"), eq("case-a")))
                .thenReturn(roles);
        var service = new CaseRelationsImpl(jdbc, null);
        assertEquals(expected, assertThrows(IllegalArgumentException.class,
                () -> service.requireSubmittable(row)).getMessage());
    }
}
