package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseNumberSequenceMapper;
import com.lawoffice.casefile.service.impl.CaseNumberServiceImpl;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.system.vo.FileUploadVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

/** 仅依赖基础文件关系表及两张新序列表的真实 MySQL 验证；测试独立租户并清理已提交的序列。 */
class CaseNumberPersistenceIT {
    private final String tenant=UUID.randomUUID().toString();
    private final LocalDate date=LocalDate.of(2026,12,5);
    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private CaseNumberServiceImpl service;

    @BeforeEach
    void connect() throws Exception {
        String url=System.getenv("CASE_TEST_JDBC_URL");
        assertNotNull(url,"请配置 CASE_TEST_JDBC_URL 指向已执行编号升级的测试数据库");
        var ds=new DriverManagerDataSource(url,System.getenv("CASE_TEST_DB_USER"),System.getenv("CASE_TEST_DB_PASSWORD"));
        var configuration=new MybatisConfiguration();configuration.addMapper(CaseNumberSequenceMapper.class);
        var factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(configuration);
        var session=new SqlSessionTemplate(factory.getObject());
        service=new CaseNumberServiceImpl(session.getMapper(CaseNumberSequenceMapper.class));
        jdbc=new JdbcTemplate(ds);tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        TenantContextHolder.setCurrentTenantId(tenant);
    }

    @AfterEach
    void clean() {
        TenantContextHolder.clear();
        if (jdbc!=null) {
            jdbc.update("DELETE FROM case_serial_sequence WHERE tenant_id=?",tenant);
            jdbc.update("DELETE FROM case_file_number_sequence WHERE tenant_id=?",tenant);
        }
    }

    @Test
    void shouldKeepMonthlySerialUniqueAcrossConcurrentTransactions() throws Exception {
        var executor=Executors.newFixedThreadPool(4);
        try {
            List<Callable<String>> work=new ArrayList<>();
            for (int index=0;index<12;index++) work.add(() -> {
                TenantContextHolder.setCurrentTenantId(tenant);
                try { return tx.execute(status -> service.allocateSerial(date)); }
                finally { TenantContextHolder.clear(); }
            });
            var allocated=new HashSet<String>();
            for (var result:executor.invokeAll(work)) allocated.add(result.get());
            assertEquals(12,allocated.size());assertTrue(allocated.contains("N2612001"));assertTrue(allocated.contains("N2612012"));
            assertEquals(12,jdbc.queryForObject("SELECT `last_value` FROM case_serial_sequence WHERE tenant_id=? AND serial_month='2026-12-01'",Integer.class,tenant));
        } finally { executor.shutdownNow(); }
    }

    @Test
    void shouldRollbackTheIncrementWhenThreeDigitCapacityIsExhausted() {
        jdbc.update("INSERT INTO case_serial_sequence(id,tenant_id,serial_month,`last_value`) VALUES(UUID(),?,'2026-12-01',999)",tenant);
        assertThrows(IllegalArgumentException.class,() -> tx.execute(status -> service.allocateSerial(date)));
        assertEquals(999,jdbc.queryForObject("SELECT `last_value` FROM case_serial_sequence WHERE tenant_id=? AND serial_month='2026-12-01'",Integer.class,tenant));
        assertEquals("N2701001",tx.execute(status -> service.allocateSerial(LocalDate.of(2027,1,1))));

        jdbc.update("INSERT INTO case_file_number_sequence(id,tenant_id,case_id,file_prefix,`last_value`) VALUES(UUID(),?,'case-a','JA',999)",tenant);
        assertThrows(IllegalArgumentException.class,() -> tx.execute(status -> service.allocateFileNumber(row(),"closure_form")));
        assertEquals(999,jdbc.queryForObject("SELECT `last_value` FROM case_file_number_sequence WHERE tenant_id=? AND case_id='case-a' AND file_prefix='JA'",Integer.class,tenant));
    }

    @Test
    void shouldKeepTenantAndMonthCountersIndependent() {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            assertEquals("N2612001",service.allocateSerial(date));
            assertEquals("N2612002",service.allocateSerial(date));
            assertEquals("N2701001",service.allocateSerial(LocalDate.of(2027,1,1)));
            TenantContextHolder.setCurrentTenantId(tenant+"-other");
            try { assertEquals("N2612001",service.allocateSerial(date)); }
            finally { TenantContextHolder.setCurrentTenantId(tenant); }
        });
    }

    @Test
    void shouldPreserveRemovedFileNumbersAndKeepPrefixesIndependent() {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String relationId=UUID.randomUUID().toString(),fileId=UUID.randomUUID().toString();
            jdbc.update("INSERT INTO sys_file_relation(id,file_id,biz_type,biz_id,biz_purpose,relation_type,tenant_id,delete_flag) VALUES(?,?,'case','case-a','closure_report',1,?,0)",relationId,fileId,tenant);
            var uploaded=new FileUploadVO();uploaded.setRelationId(relationId);uploaded.setFileId(fileId);
            String first=service.allocateFileNumber(row(),"closure_report");
            service.assignFileNumber(row(),uploaded,first);
            assertEquals("JAN2612001001",uploaded.getFileNo());
            assertEquals(first,jdbc.queryForObject("SELECT file_no FROM sys_file_relation WHERE id=?",String.class,relationId));
            jdbc.update("UPDATE sys_file_relation SET delete_flag=1 WHERE id=?",relationId);
            assertEquals("JAN2612001002",service.allocateFileNumber(row(),"closure_form"));
            assertEquals("HTN2612001001",service.allocateFileNumber(row(),"contract"));
            assertEquals("FJN2612001001",service.allocateFileNumber(row(),"other"));
            assertThrows(IllegalStateException.class,() -> service.assignFileNumber(row(),uploaded,"JAN2612001002"));
        });
    }

    @Test
    void shouldAssignOnlyTheCurrentCasesActiveAttachmentRelations() {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String relationId=UUID.randomUUID().toString(),fileId=UUID.randomUUID().toString();
            jdbc.update("INSERT INTO sys_file_relation(id,file_id,biz_type,biz_id,relation_type,tenant_id,delete_flag) VALUES(?,?,'case','foreign-case',1,?,0)",relationId,fileId,tenant);
            var uploaded=new FileUploadVO();uploaded.setRelationId(relationId);uploaded.setFileId(fileId);
            assertThrows(IllegalStateException.class,() -> service.assignFileNumber(row(),uploaded,"FJN2612001001"));
            jdbc.update("UPDATE sys_file_relation SET biz_id='case-a',relation_type=3 WHERE id=?",relationId);
            assertThrows(IllegalStateException.class,() -> service.assignFileNumber(row(),uploaded,"FJN2612001001"));
            jdbc.update("UPDATE sys_file_relation SET relation_type=1,biz_type='message' WHERE id=?",relationId);
            assertThrows(IllegalStateException.class,() -> service.assignFileNumber(row(),uploaded,"FJN2612001001"));
            jdbc.update("UPDATE sys_file_relation SET biz_type='case',tenant_id=? WHERE id=?",tenant+"-other",relationId);
            assertThrows(IllegalStateException.class,() -> service.assignFileNumber(row(),uploaded,"FJN2612001001"));
            assertNull(jdbc.queryForObject("SELECT file_no FROM sys_file_relation WHERE id=?",String.class,relationId));
        });
    }

    private CaseRecord row() {
        var row=new CaseRecord();row.setId("case-a");row.setTenantId(tenant);row.setCaseSerialNo("N2612001");return row;
    }
}
