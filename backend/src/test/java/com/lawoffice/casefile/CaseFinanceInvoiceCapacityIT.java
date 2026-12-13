package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.lawoffice.casefile.constant.CaseFinanceRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.mapper.CaseBusinessActionMapper;
import com.lawoffice.casefile.mapper.CaseFinanceSummaryMapper;
import com.lawoffice.casefile.mapper.CaseFinanceTransactionMapper;
import com.lawoffice.casefile.mapper.CaseIntakeClientMapper;
import com.lawoffice.casefile.mapper.CaseIntakeFeeMapper;
import com.lawoffice.casefile.mapper.CaseInvoiceAllocationMapper;
import com.lawoffice.casefile.mapper.CaseInvoiceMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.mapper.CaseUserRelationMapper;
import com.lawoffice.casefile.req.CaseFinanceRequest;
import com.lawoffice.casefile.service.ICaseFinanceNotificationService;
import com.lawoffice.casefile.service.ICaseInvoiceService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.impl.CaseAccessServiceImpl;
import com.lawoffice.casefile.service.impl.CaseFinanceServiceImpl;
import com.lawoffice.framework.config.MybatisPlusConfig;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.config.TenantLineHandlerImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.service.IUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 真实 MySQL 发票收费额度测试，使用 CASE_TEST_JDBC_URL 指定的已升级测试库。 */
class CaseFinanceInvoiceCapacityIT {
    private final String tenant = UUID.randomUUID().toString();
    private final IUserService users = mock(IUserService.class);
    private final ICaseReviewAccessService roles = mock(ICaseReviewAccessService.class);
    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private CaseAccessServiceImpl access;
    private CaseFinanceServiceImpl finance;

    @BeforeEach
    void connect() throws Exception {
        String url = System.getenv("CASE_TEST_JDBC_URL");
        assertNotNull(url, "请配置 CASE_TEST_JDBC_URL 指向已升级的 MySQL 测试库");
        var dataSource = new DriverManagerDataSource(url, System.getenv("CASE_TEST_DB_USER"),
                System.getenv("CASE_TEST_DB_PASSWORD"));
        var configuration = new MybatisConfiguration();
        configuration.addMapper(CaseRecordMapper.class);
        configuration.addMapper(CaseFinanceTransactionMapper.class);
        configuration.addMapper(CaseFinanceSummaryMapper.class);
        configuration.addMapper(CaseIntakeFeeMapper.class);
        configuration.addMapper(CaseIntakeClientMapper.class);
        configuration.addMapper(CaseInvoiceMapper.class);
        configuration.addMapper(CaseInvoiceAllocationMapper.class);
        configuration.addMapper(CaseBusinessActionMapper.class);
        configuration.addMapper(CaseUserRelationMapper.class);
        var plugins = new MybatisPlusConfig();
        ReflectionTestUtils.setField(plugins, "tenantLineHandler", new TenantLineHandlerImpl());
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setConfiguration(configuration);
        factory.setPlugins(plugins.mybatisPlusInterceptor());
        var session = new SqlSessionTemplate(factory.getObject());
        jdbc = new JdbcTemplate(dataSource);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        when(users.getUserPermissionsInCurrentTenant(anyString()))
                .thenReturn(List.of(permission(CaseRules.VIEW), permission(CaseRules.EDIT)));
        when(roles.isFinanceManager(any())).thenReturn(true);
        when(roles.operatorName(any())).thenAnswer(call -> ((RequestContext) call.getArgument(0)).getUserId());
        var invoices = mock(ICaseInvoiceService.class);
        when(invoices.list(anyString(), any())).thenReturn(List.of());
        access = new CaseAccessServiceImpl(session.getMapper(CaseRecordMapper.class), users, jdbc, roles);
        finance = new CaseFinanceServiceImpl(access, roles, users, invoices,
                mock(ICaseFinanceNotificationService.class), session.getMapper(CaseFinanceTransactionMapper.class),
                session.getMapper(CaseFinanceSummaryMapper.class), session.getMapper(CaseIntakeFeeMapper.class),
                session.getMapper(CaseIntakeClientMapper.class), session.getMapper(CaseInvoiceMapper.class),
                session.getMapper(CaseInvoiceAllocationMapper.class), session.getMapper(CaseBusinessActionMapper.class),
                session.getMapper(CaseRecordMapper.class), session.getMapper(CaseUserRelationMapper.class));
        TenantContextHolder.setCurrentTenantId(tenant);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void shouldAllowOnlyOneConcurrentReceiptAfterBothTransactionsReadAnOldSnapshot() throws Exception {
        String caseId = UUID.randomUUID().toString();
        String invoiceId = UUID.randomUUID().toString();
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            insertCase(caseId);
            insertInvoice(invoiceId, caseId, CaseFinanceRules.INVOICE_ISSUED);
            var first = executor.submit(() -> submitConcurrentReceipt(caseId, invoiceId, "first", ready, start));
            var second = executor.submit(() -> submitConcurrentReceipt(caseId, invoiceId, "second", ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS), "两个事务应先完成普通读");
            start.countDown();
            String firstFailure = first.get(20, TimeUnit.SECONDS);
            String secondFailure = second.get(20, TimeUnit.SECONDS);
            assertEquals(1, Stream.of(firstFailure, secondFailure).filter(Objects::isNull).count());
            String failure = Stream.of(firstFailure, secondFailure).filter(Objects::nonNull).findFirst().orElseThrow();
            assertEquals("收款金额不能超过关联发票的剩余可关联金额", failure);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM case_finance_transaction "
                    + "WHERE tenant_id=? AND case_id=? AND transaction_type='receipt'", Integer.class, tenant, caseId));
            assertEquals(new BigDecimal("70.00"), jdbc.queryForObject("SELECT SUM(amount) FROM case_finance_transaction "
                    + "WHERE tenant_id=? AND case_id=? AND transaction_type='receipt'", BigDecimal.class, tenant, caseId));
            assertEquals(1L, jdbc.queryForObject("SELECT revision FROM case_record WHERE tenant_id=? AND id=?",
                    Long.class, tenant, caseId));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(20, TimeUnit.SECONDS), "并发事务应结束后再清理测试数据");
            deleteCaseFixture(caseId);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"approved", "issued"})
    void shouldExcludeEditedReceiptAndRetainPendingReceiptCapacityAfterRefund(String invoiceStatus) {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String caseId = UUID.randomUUID().toString();
            String invoiceId = UUID.randomUUID().toString();
            String receiptId = UUID.randomUUID().toString();
            insertCase(caseId);
            insertInvoice(invoiceId, caseId, invoiceStatus);
            insertReceipt(receiptId, caseId, invoiceId, "70.00", CaseFinanceRules.APPROVED,
                    CaseFinanceRules.CONFIRMED, CaseFinanceRules.SETTLEMENT_COMPLETED);
            insertReceipt(UUID.randomUUID().toString(), caseId, invoiceId, "30.00", CaseFinanceRules.PENDING,
                    CaseFinanceRules.PENDING, CaseFinanceRules.SETTLEMENT_PENDING);
            insertCompletedRefund(caseId, invoiceId);

            jdbc.update("UPDATE case_finance_transaction SET invoice_status='unissued' WHERE tenant_id=? AND id=?",
                    tenant, receiptId);
            var error = assertThrows(IllegalArgumentException.class, () -> finance.updateTransaction(
                    update(caseId, receiptId, 0L, "70.01", CaseFinanceRules.INVOICE_ISSUED, invoiceId), context()));
            assertEquals("收款金额不能超过关联发票的剩余可关联金额", error.getMessage());
            finance.updateTransaction(update(caseId, receiptId, 0L, "70.00", CaseFinanceRules.INVOICE_ISSUED,
                    invoiceId), context());
            var lockedError = assertThrows(IllegalArgumentException.class, () -> finance.updateTransaction(
                    update(caseId, receiptId, 1L, "70.00", CaseFinanceRules.INVOICE_UNISSUED, null), context()));
            assertEquals("已开票的收支明细不可编辑或删除", lockedError.getMessage());
            assertEquals(new BigDecimal("70.00"), receiptAmount(receiptId));
            assertEquals(1L, jdbc.queryForObject("SELECT revision FROM case_record WHERE tenant_id=? AND id=?",
                    Long.class, tenant, caseId));
        });
    }

    @Test
    void shouldClearStaleInvoiceIdWhenUpdatingUnissuedReceipt() {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String caseId = UUID.randomUUID().toString();
            String invoiceId = UUID.randomUUID().toString();
            String receiptId = UUID.randomUUID().toString();
            insertCase(caseId);
            insertInvoice(invoiceId, caseId, CaseFinanceRules.INVOICE_ISSUED);
            insertReceipt(receiptId, caseId, invoiceId, "70.00", CaseFinanceRules.APPROVED,
                    CaseFinanceRules.CONFIRMED, CaseFinanceRules.SETTLEMENT_COMPLETED);

            jdbc.update("UPDATE case_finance_transaction SET invoice_status='unissued' WHERE tenant_id=? AND id=?",
                    tenant, receiptId);

            // 旧客户端即使同时提交原发票 ID，未开票状态也应显式清空持久化关联。
            finance.updateTransaction(update(caseId, receiptId, 0L, "70.00", CaseFinanceRules.INVOICE_UNISSUED,
                    invoiceId), context());

            assertNull(jdbc.queryForObject("SELECT invoice_id FROM case_finance_transaction WHERE tenant_id=? AND id=?",
                    String.class, tenant, receiptId));
            assertEquals(CaseFinanceRules.INVOICE_UNISSUED, jdbc.queryForObject("SELECT invoice_status "
                    + "FROM case_finance_transaction WHERE tenant_id=? AND id=?", String.class, tenant, receiptId));
            assertEquals(new BigDecimal("70.00"), receiptAmount(receiptId));
        });
    }

    private String submitConcurrentReceipt(String caseId, String invoiceId, String key,
                                           CountDownLatch ready, CountDownLatch start) {
        TenantContextHolder.setCurrentTenantId(tenant);
        try {
            tx.executeWithoutResult(status -> {
                // 提前建立可重复读快照，确保锁后额度查询会读取竞争事务刚提交的收费。
                assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM case_finance_transaction "
                        + "WHERE tenant_id=? AND case_id=?", Integer.class, tenant, caseId));
                ready.countDown();
                await(start);
                var row = access.require(caseId, context(), true, null);
                finance.submitTransaction(new CaseFinanceRequest.SubmitTransaction(caseId, row.getRevision(),
                        CaseFinanceRules.RECEIPT, new BigDecimal("70.00"), CaseFinanceRules.LAWYER_FEE,
                        "测试付款人", null, null, LocalDateTime.of(2026, 12, 13, 10, 0), "bank_transfer",
                        CaseFinanceRules.INVOICE_ISSUED, invoiceId, null, 0, null, null, null, key, null), context());
            });
            return null;
        } catch (IllegalArgumentException error) {
            return error.getMessage();
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void insertCase(String caseId) {
        jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_title,case_type,source_type,case_status,"
                        + "current_stage,revision,create_by) VALUES(?,?,?,'发票容量测试','civil','personal',"
                        + "'contract_effective','closing',0,'finance')", caseId, tenant, caseId.replace("-", ""));
        jdbc.update("INSERT INTO case_intake_fee(id,tenant_id,case_id,fee_method,target_amount,cumulative_receivable) "
                        + "VALUES(?,?,?,'one_time',1000,1000)", UUID.randomUUID().toString(), tenant, caseId);
    }

    private void insertInvoice(String invoiceId, String caseId, String status) {
        jdbc.update("INSERT INTO case_invoice(id,tenant_id,case_id,invoice_title,invoice_type,invoice_status,"
                        + "invoice_amount,applicant_user_id,applied_at,revision) "
                        + "VALUES(?,?,?,'测试发票','normal',?,100,'finance',NOW(),0)", invoiceId, tenant, caseId, status);
    }

    private void insertReceipt(String receiptId, String caseId, String invoiceId, String amount,
                               String approvalStatus, String transactionStatus, String settlementStatus) {
        jdbc.update("INSERT INTO case_finance_transaction(id,tenant_id,case_id,invoice_id,transaction_type,"
                        + "transaction_status,approval_status,settlement_status,fee_type,counterparty_name,amount,"
                        + "occurred_at,payment_method,invoice_status,applicant_user_id,idempotency_key) "
                        + "VALUES(?,?,?,?,'receipt',?,?,?,'lawyer_fee','测试付款人',?,NOW(),'bank_transfer','issued','finance',?)",
                receiptId, tenant, caseId, invoiceId, transactionStatus, approvalStatus, settlementStatus,
                new BigDecimal(amount), receiptId);
    }

    private void insertCompletedRefund(String caseId, String invoiceId) {
        String refundId = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO case_finance_transaction(id,tenant_id,case_id,invoice_id,transaction_type,"
                        + "transaction_status,approval_status,settlement_status,amount,occurred_at,applicant_user_id,idempotency_key) "
                        + "VALUES(?,?,?,?,'refund','confirmed','approved','completed',30,NOW(),'finance',?)",
                refundId, tenant, caseId, invoiceId, refundId);
    }

    private void deleteCaseFixture(String caseId) {
        jdbc.update("DELETE FROM case_finance_transaction WHERE tenant_id=? AND case_id=?", tenant, caseId);
        jdbc.update("DELETE FROM case_finance_summary WHERE tenant_id=? AND case_id=?", tenant, caseId);
        jdbc.update("DELETE FROM case_business_action WHERE tenant_id=? AND case_id=?", tenant, caseId);
        jdbc.update("DELETE FROM case_invoice WHERE tenant_id=? AND case_id=?", tenant, caseId);
        jdbc.update("DELETE FROM case_intake_fee WHERE tenant_id=? AND case_id=?", tenant, caseId);
        jdbc.update("DELETE FROM case_record WHERE tenant_id=? AND id=?", tenant, caseId);
    }

    private BigDecimal receiptAmount(String receiptId) {
        return jdbc.queryForObject("SELECT amount FROM case_finance_transaction WHERE tenant_id=? AND id=?",
                BigDecimal.class, tenant, receiptId);
    }

    private CaseFinanceRequest.UpdateTransaction update(String caseId, String receiptId, Long revision,
                                                         String amount, String invoiceStatus, String invoiceId) {
        return new CaseFinanceRequest.UpdateTransaction(caseId, revision, receiptId, new BigDecimal(amount),
                CaseFinanceRules.LAWYER_FEE, "测试付款人", null, null, LocalDateTime.of(2026, 12, 13, 10, 0),
                "bank_transfer", invoiceStatus, invoiceId, null, 0, null, null, null, null);
    }

    private RequestContext context() {
        return RequestContext.builder().tenantId(tenant).userId("finance").username("finance").build();
    }

    private Permission permission(String code) {
        var permission = new Permission();
        permission.setPerms(code);
        return permission;
    }

    private void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS), "并发事务应及时开始");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("并发测试被中断", error);
        }
    }
}
