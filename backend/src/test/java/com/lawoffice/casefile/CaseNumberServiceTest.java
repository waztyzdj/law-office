package com.lawoffice.casefile;

import com.lawoffice.casefile.constant.CaseType;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseNumberSequenceMapper;
import com.lawoffice.casefile.service.impl.CaseNumberServiceImpl;
import com.lawoffice.framework.config.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.lawoffice.system.vo.FileUploadVO;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;

class CaseNumberServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 20);
    private static final LocalDate YEAR_KEY = LocalDate.of(2026, 1, 1);
    private final CaseNumberSequenceMapper mapper = mock(CaseNumberSequenceMapper.class);
    private final CaseNumberServiceImpl service = new CaseNumberServiceImpl(mapper);

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void shouldFormatCivilNumberForCurrentTenantAndYear() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(mapper.readAllocatedValue("tenant-a", "civil", YEAR_KEY)).thenReturn(1);

        assertEquals("【2026】粤敬德民字第0001号", service.allocate(CaseType.CIVIL, DATE));
        verify(mapper).advance(anyString(), eq("tenant-a"), eq("civil"), eq(YEAR_KEY));
    }

    @Test
    void shouldUseChinesePrefixesForSupportedCaseTypes() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(mapper.readAllocatedValue(anyString(), anyString(), eq(YEAR_KEY))).thenReturn(1);

        assertEquals("【2026】粤敬德刑字第0001号", service.allocate(CaseType.CRIMINAL, DATE));
        assertEquals("【2026】粤敬德非诉字第0001号", service.allocate(CaseType.NON_LITIGATION, DATE));
        assertEquals("【2026】粤敬德咨询字第0001号", service.allocate(CaseType.LEGAL_ADVISER, DATE));
    }

    @Test
    void shouldUseAnnualSequenceAndExpandBeyondFourDigits() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(mapper.readAllocatedValue("tenant-a", "civil", YEAR_KEY)).thenReturn(10000);

        assertEquals("【2026】粤敬德民字第10000号", service.allocate(CaseType.CIVIL, DATE.plusDays(1)));
        verify(mapper).advance(anyString(), eq("tenant-a"), eq("civil"), eq(YEAR_KEY));
    }

    @Test
    void shouldRejectMissingTenantBeforeQueryingDatabase() {
        TenantContextHolder.clear();

        assertThrows(IllegalArgumentException.class, () -> service.allocate(CaseType.CIVIL, DATE));
        verifyNoInteractions(mapper);
    }

    @Test
    void shouldAllocateSharedMonthlySerialWithoutCaseTypeDimension() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(mapper.readSerial("tenant-a",DATE.withDayOfMonth(1))).thenReturn(1,2);
        assertEquals("N2611001",service.allocateSerial(DATE));
        assertEquals("N2611002",service.allocateSerial(DATE.plusDays(1)));
        verify(mapper,times(2)).advanceSerial(anyString(),eq("tenant-a"),eq(LocalDate.of(2026,11,1)));
    }

    @Test
    void shouldStartIndependentMonthAndTenantScopes() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(mapper.readSerial("tenant-a",LocalDate.of(2026,12,1))).thenReturn(1);
        assertEquals("N2612001",service.allocateSerial(LocalDate.of(2026,12,31)));
        TenantContextHolder.setCurrentTenantId("tenant-b");
        when(mapper.readSerial("tenant-b",LocalDate.of(2026,12,1))).thenReturn(1);
        assertEquals("N2612001",service.allocateSerial(LocalDate.of(2026,12,1)));
    }

    @Test
    void shouldKeepThreeDigitsAndRejectMonthlyCapacityOverflow() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(mapper.readSerial("tenant-a",DATE.withDayOfMonth(1))).thenReturn(999,1000);
        assertEquals("N2611999",service.allocateSerial(DATE));
        assertThrows(IllegalArgumentException.class,() -> service.allocateSerial(DATE));
    }

    @ParameterizedTest
    @ValueSource(strings={"closure_fee_receipt","closure_main_material","closure_result_document",
            "closure_report","closure_form","closure_other"})
    void shouldShareOneClosurePrefixSequenceForAllSixCategories(String purpose) {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(mapper.readFile("tenant-a","case-a","JA")).thenReturn(1,2);
        assertEquals("JAN2611001001",service.allocateFileNumber(row(),purpose));
        assertEquals("JAN2611001002",service.allocateFileNumber(row(),purpose));
        verify(mapper,times(2)).advanceFile(anyString(),eq("tenant-a"),eq("case-a"),eq("JA"));
    }

    @Test
    void shouldUseIndependentContractAndGeneralFileSequencesWithoutResettingCounters() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(mapper.readFile("tenant-a","case-a","HT")).thenReturn(7,8);
        when(mapper.readFile("tenant-a","case-a","FJ")).thenReturn(1,2);
        assertEquals("HTN2611001007",service.allocateFileNumber(row(),"contract"));
        assertEquals("FJN2611001001",service.allocateFileNumber(row(),"other"));
        assertEquals("FJN2611001002",service.allocateFileNumber(row(),"conflict_waiver"));
        assertEquals("HTN2611001008",service.allocateFileNumber(row(),"contract"));
    }

    @Test
    void shouldRejectFileCapacityOverflowAndUnmigratedOrCrossTenantCases() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        when(mapper.readFile("tenant-a","case-a","HT")).thenReturn(1000);
        assertThrows(IllegalArgumentException.class,() -> service.allocateFileNumber(row(),"contract"));
        var noSerial=row();noSerial.setCaseSerialNo(null);
        assertThrows(IllegalArgumentException.class,() -> service.allocateFileNumber(noSerial,"other"));
        var foreign=row();foreign.setTenantId("tenant-b");
        assertThrows(IllegalArgumentException.class,() -> service.allocateFileNumber(foreign,"other"));
        verify(mapper,never()).advanceFile(anyString(),eq("tenant-a"),eq("case-a"),eq("FJ"));
    }

    @Test
    void shouldAssignNumberToExactlyTheUploadedRelation() {
        TenantContextHolder.setCurrentTenantId("tenant-a");
        var uploaded=new FileUploadVO();uploaded.setRelationId("relation-a");uploaded.setFileId("file-a");
        when(mapper.assignFileNumber("tenant-a","case-a","relation-a","file-a","HTN2611001001")).thenReturn(1);
        service.assignFileNumber(row(),uploaded,"HTN2611001001");
        assertEquals("HTN2611001001",uploaded.getFileNo());
        assertThrows(IllegalStateException.class,() -> service.assignFileNumber(row(),uploaded,"HTN2611001002"));
        assertThrows(IllegalArgumentException.class,() -> service.assignFileNumber(row(),uploaded,"HTN2611002001"));
        assertThrows(IllegalArgumentException.class,() -> service.assignFileNumber(row(),uploaded,"HTN2611001000"));
    }

    private CaseRecord row() {
        var row=new CaseRecord();row.setId("case-a");row.setTenantId("tenant-a");row.setCaseSerialNo("N2611001");return row;
    }
}
