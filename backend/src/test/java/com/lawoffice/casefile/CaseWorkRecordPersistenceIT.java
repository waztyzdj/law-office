package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseChangeRecord;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseChangeRecordMapper;
import com.lawoffice.casefile.mapper.CaseUserRelationMapper;
import com.lawoffice.casefile.mapper.CaseWorkRecordMapper;
import com.lawoffice.casefile.req.CaseWorkRecordRequest;
import com.lawoffice.casefile.service.*;
import com.lawoffice.casefile.service.impl.CaseWorkRecordServiceImpl;
import com.lawoffice.framework.config.MybatisPlusConfig;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.config.TenantLineHandlerImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.service.impl.SysFileMetadataServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 仅手动指定独立MySQL测试库后运行；预先执行办案记录升级，所有测试写入均在事务中回滚。 */
class CaseWorkRecordPersistenceIT {
    private final String tenant = UUID.randomUUID().toString();
    private final String caseId = UUID.randomUUID().toString();
    private final RequestContext context = RequestContext.builder().tenantId(tenant).userId("handler")
            .username("handler").build();
    private JdbcTemplate jdbc;
    private TransactionTemplate transaction;
    private CaseWorkRecordMapper records;
    private CaseWorkRecordServiceImpl service;

    @BeforeEach
    void connect() throws Exception {
        String url = System.getenv("CASE_TEST_JDBC_URL");
        assertNotNull(url, "请配置独立CASE_TEST_JDBC_URL测试库，不得连接业务数据库");
        var dataSource = new DriverManagerDataSource(url, System.getenv("CASE_TEST_DB_USER"), System.getenv("CASE_TEST_DB_PASSWORD"));
        var configuration = new MybatisConfiguration();
        configuration.addMapper(CaseWorkRecordMapper.class);
        configuration.addMapper(CaseUserRelationMapper.class);
        configuration.addMapper(CaseChangeRecordMapper.class);
        var plugins = new MybatisPlusConfig();
        ReflectionTestUtils.setField(plugins, "tenantLineHandler", new TenantLineHandlerImpl());
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource); factory.setConfiguration(configuration);
        factory.setPlugins(plugins.mybatisPlusInterceptor());
        var session = new SqlSessionTemplate(factory.getObject());
        records = session.getMapper(CaseWorkRecordMapper.class);
        var users = mock(IUserService.class);
        var edit = new Permission(); edit.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant("handler")).thenReturn(List.of(edit));
        var operators = mock(ICaseReviewAccessService.class);
        when(operators.operatorName(context)).thenReturn("测试办理人");
        var files = mock(ISysFilesService.class);
        when(files.listFilesByBiz("case", caseId)).thenReturn(List.of());
        var access = mock(ICaseAccessService.class);
        var caseRow = new CaseRecord(); caseRow.setId(caseId); caseRow.setTenantId(tenant);
        when(access.require(eq(caseId), eq(context), anyBoolean(), isNull())).thenReturn(caseRow);
        var changes = mock(ICaseChangeRecordService.class);
        when(changes.save(any(CaseChangeRecord.class))).thenAnswer(invocation ->
                session.getMapper(CaseChangeRecordMapper.class).insert(invocation.getArgument(0, CaseChangeRecord.class)) == 1);
        service = new CaseWorkRecordServiceImpl(records, session.getMapper(CaseUserRelationMapper.class), access,
                users, operators, files, new SysFileMetadataServiceImpl(), mock(ICaseNumberService.class), changes);
        jdbc = new JdbcTemplate(dataSource);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        TenantContextHolder.setCurrentTenantId(tenant);
    }

    @AfterEach
    void clearTenant() { TenantContextHolder.clear(); }

    @Test
    void shouldPersistJsonDateVersionAndSoftDeleteWithTenantScopedQueries() {
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly();
            jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,relation_type,delete_flag) VALUES(?,?,?,?,?,0)",
                    UUID.randomUUID().toString(), tenant, caseId, "handler", "lead_lawyer");
            var created = service.saveRecord(new CaseWorkRecordRequest.Save(null, caseId, LocalDate.of(2026, 12, 5), "核对证据", null, List.of()), List.of(), context);
            var reloaded = records.selectById(created.getId());
            assertEquals(LocalDate.of(2026, 12, 5), reloaded.getWorkDate());
            assertEquals("[]", reloaded.getFileRelationIds());
            assertEquals(0L, reloaded.getRevision());
            var updated = service.saveRecord(new CaseWorkRecordRequest.Save(created.getId(), caseId, created.getWorkDate(), "提交材料", 0L, List.of()), List.of(), context);
            assertEquals(1L, updated.getRevision());
            assertThrows(IllegalArgumentException.class, () -> service.deleteRecord(new CaseWorkRecordRequest.Delete(created.getId(), 0L), context));
            assertEquals(1, service.listForCase(caseId, context).getRecords().size());
            TenantContextHolder.setCurrentTenantId("different-tenant");
            assertNull(records.selectById(created.getId()));
            TenantContextHolder.setCurrentTenantId(tenant);
            service.deleteRecord(new CaseWorkRecordRequest.Delete(created.getId(), 1L), context);
            assertTrue(service.listForCase(caseId, context).getRecords().isEmpty());
            assertEquals(1, records.selectById(created.getId()).getDeleteFlag());
            assertEquals(2L, records.selectById(created.getId()).getRevision());
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM case_change_record WHERE tenant_id=? AND case_id=?", Integer.class, tenant, caseId));
        });
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM case_work_record WHERE tenant_id=?", Integer.class, tenant));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM case_change_record WHERE tenant_id=?", Integer.class, tenant));
    }
}
