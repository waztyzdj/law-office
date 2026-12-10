package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.mapper.*;
import com.lawoffice.casefile.req.CaseInvoiceRequest;
import com.lawoffice.casefile.req.CaseLetterRequest;
import com.lawoffice.casefile.service.ICaseApplicationNotificationService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.ICaseUserAddressService;
import com.lawoffice.casefile.service.ICaseNumberService;
import com.lawoffice.casefile.service.ICaseRelations;
import com.lawoffice.casefile.service.impl.CaseAccessServiceImpl;
import com.lawoffice.casefile.service.impl.CaseInvoiceServiceImpl;
import com.lawoffice.casefile.service.impl.CaseInvoiceContentPolicy;
import com.lawoffice.casefile.service.impl.CaseLetterServiceImpl;
import com.lawoffice.casefile.service.impl.CaseTodoServiceImpl;
import com.lawoffice.framework.config.MybatisPlusConfig;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.config.TenantLineHandlerImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.vo.FileUploadVO;
import com.lawoffice.system.mapper.TenantMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 真实MySQL测试；仅使用显式配置的测试库，需基础DDL、lifecycle、application review及letter content升级。 */
class CaseApplicationPersistenceIT {
    private final String tenant=UUID.randomUUID().toString();
    private final IUserService users=mock(IUserService.class);
    private final ICaseReviewAccessService roles=mock(ICaseReviewAccessService.class);
    private final ICaseApplicationNotificationService notifications=mock(ICaseApplicationNotificationService.class);
    private final ISysFilesService invoiceFiles=mock(ISysFilesService.class);
    private final ICaseNumberService fileNumbers=mock(ICaseNumberService.class);
    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private SqlSessionTemplate session;
    private CaseAccessServiceImpl access;
    private CaseTodoServiceImpl todos;
    private CaseInvoiceServiceImpl invoices;
    private CaseLetterServiceImpl letters;

    @BeforeEach
    void connect() throws Exception {
        String url=System.getenv("CASE_TEST_JDBC_URL");
        assertNotNull(url,"请配置 CASE_TEST_JDBC_URL 指向已升级的MySQL测试库");
        var ds=new DriverManagerDataSource(url,System.getenv("CASE_TEST_DB_USER"),System.getenv("CASE_TEST_DB_PASSWORD"));
        var config=new MybatisConfiguration();
        config.addMapper(CaseRecordMapper.class);config.addMapper(CaseInvoiceMapper.class);
        config.addMapper(CaseContractMapper.class);config.addMapper(CaseBusinessActionMapper.class);
        config.addMapper(CaseInvoiceAllocationMapper.class);
        config.addMapper(CaseTodoMapper.class);
        config.addMapper(CaseLetterMapper.class);
        var plugins=new MybatisPlusConfig();
        ReflectionTestUtils.setField(plugins,"tenantLineHandler",new TenantLineHandlerImpl());
        var factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);
        factory.setPlugins(plugins.mybatisPlusInterceptor());
        session=new SqlSessionTemplate(factory.getObject());
        jdbc=new JdbcTemplate(ds);tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        when(users.getUserPermissionsInCurrentTenant(anyString())).thenReturn(List.of(permission(CaseRules.VIEW),permission(CaseRules.EDIT)));
        when(roles.isRiskManager(any())).thenAnswer(call -> ((RequestContext)call.getArgument(0)).getUserId().startsWith("risk"));
        when(roles.isFinanceManager(any())).thenAnswer(call -> ((RequestContext)call.getArgument(0)).getUserId().startsWith("finance"));
        when(roles.operatorName(any())).thenAnswer(call -> ((RequestContext)call.getArgument(0)).getUserId());
        when(fileNumbers.allocateFileNumber(any(),anyString())).thenReturn("FJN26012001");
        var uploadedInvoice = new FileUploadVO();
        uploadedInvoice.setFileId("invoice-file");uploadedInvoice.setRelationId("invoice-file-relation");
        uploadedInvoice.setFileName("invoice.pdf");uploadedInvoice.setFileType("application/pdf");
        when(invoiceFiles.uploadFile(anyString(),any(),any())).thenReturn(uploadedInvoice);
        access=new CaseAccessServiceImpl(session.getMapper(CaseRecordMapper.class),users,jdbc,roles);
        todos=new CaseTodoServiceImpl(access,roles,session.getMapper(CaseTodoMapper.class));
        invoices=new CaseInvoiceServiceImpl(access,roles,users,mock(ICaseUserAddressService.class),
                session.getMapper(CaseInvoiceMapper.class),session.getMapper(CaseContractMapper.class),
                session.getMapper(CaseInvoiceAllocationMapper.class),
                session.getMapper(CaseRecordMapper.class),session.getMapper(CaseBusinessActionMapper.class),jdbc,notifications,
                invoiceFiles,fileNumbers);
        letters=new CaseLetterServiceImpl(access,roles,notifications,users,session.getMapper(CaseLetterMapper.class),
                session.getMapper(CaseRecordMapper.class),session.getMapper(CaseBusinessActionMapper.class),
                mock(ICaseUserAddressService.class),mock(ICaseRelations.class),mock(TenantMapper.class));
        TenantContextHolder.setCurrentTenantId(tenant);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @ParameterizedTest
    @ValueSource(strings = {CaseRules.CO, CaseRules.ASSIST, CaseRules.SALES})
    void shouldShowInvoicesAndOnlyOwnAllocationWithCaseViewPermission(String relationType) {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String caseId = UUID.randomUUID().toString();
            String sharedInvoice = UUID.randomUUID().toString();
            String otherInvoice = UUID.randomUUID().toString();
            var viewer = context("member");
            when(users.getUserPermissionsInCurrentTenant(viewer.getUserId()))
                    .thenReturn(List.of(permission(CaseRules.VIEW)));
            insertCase(caseId, tenant);
            insertCaseMember(caseId, viewer.getUserId(), relationType);
            insertCaseMember(caseId, "lead-user", CaseRules.LEAD);
            insertInvoice(sharedInvoice, caseId, tenant);
            insertInvoice(otherInvoice, caseId, tenant);
            // 历史分配保留当时的角色快照，查看权限按用户 ID 判断。
            insertInvoiceAllocation(UUID.randomUUID().toString(), sharedInvoice, caseId, viewer.getUserId(),
                    CaseRules.CO, "成员甲", new BigDecimal("37.5000"), new BigDecimal("37.50"));
            insertInvoiceAllocation(UUID.randomUUID().toString(), sharedInvoice, caseId, "lead-user",
                    CaseRules.LEAD, "主办律师", new BigDecimal("62.5000"), new BigDecimal("62.50"));
            insertInvoiceAllocation(UUID.randomUUID().toString(), otherInvoice, caseId, "lead-user",
                    CaseRules.LEAD, "主办律师", new BigDecimal("100.0000"), new BigDecimal("100.00"));

            var listed = invoices.list(caseId, viewer);
            assertEquals(2, listed.size());
            var listedShared = listed.stream().filter(item -> sharedInvoice.equals(item.getId())).findFirst().orElseThrow();
            var listedOther = listed.stream().filter(item -> otherInvoice.equals(item.getId())).findFirst().orElseThrow();
            for (var invoice : List.of(listedShared, invoices.detail(sharedInvoice, viewer))) {
                assertEquals("测试发票", invoice.getInvoiceTitle());
                assertEquals(1, invoice.getAllocations().size());
                var allocation = invoice.getAllocations().get(0);
                assertEquals(viewer.getUserId(), allocation.getSubjectId());
                assertEquals(new BigDecimal("37.5000"), allocation.getAllocationRatio());
            }
            assertTrue(listedOther.getAllocations().isEmpty());
            assertTrue(invoices.detail(otherInvoice, viewer).getAllocations().isEmpty());
        });
    }

    @Test
    void shouldReturnEachInvoiceAllocationOnlyToItsAssigneeAndMoveConsentToDone() {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String caseId=UUID.randomUUID().toString();
            String invoiceId=UUID.randomUUID().toString();
            String leadAllocationId=UUID.randomUUID().toString();
            String coAllocationId=UUID.randomUUID().toString();
            String assistantAllocationId=UUID.randomUUID().toString();
            insertCase(caseId,tenant);insertInvoice(invoiceId,caseId,tenant);
            insertCaseMember(caseId,"lead-user","lead_lawyer");
            insertCaseMember(caseId,"co-user","co_lawyer");
            insertCaseMember(caseId,"assistant-user","legal_assistant");
            insertInvoiceAllocation(leadAllocationId,invoiceId,caseId,"lead-user","lead_lawyer","主办律师",
                    new BigDecimal("50.0000"),new BigDecimal("50.00"));
            insertInvoiceAllocation(coAllocationId,invoiceId,caseId,"co-user","co_lawyer","协办律师",
                    new BigDecimal("25.0000"),new BigDecimal("25.00"));
            insertInvoiceAllocation(assistantAllocationId,invoiceId,caseId,"assistant-user","legal_assistant","律师助理",
                    new BigDecimal("25.0000"),new BigDecimal("25.00"));

            assertPersonalAllocationTodo("lead-user",leadAllocationId,caseId,invoiceId);
            assertPersonalAllocationTodo("co-user",coAllocationId,caseId,invoiceId);
            assertPersonalAllocationTodo("assistant-user",assistantAllocationId,caseId,invoiceId);
            assertEquals(0,todos.count(false,context("unassigned-user")));
            assertEquals(0,todos.count(false,context("finance-a")));

            jdbc.update("UPDATE case_invoice_allocation SET consent_status='agreed',consent_at=NOW() WHERE tenant_id=? AND id=?",tenant,coAllocationId);
            session.clearCache();
            assertEquals(0,todos.count(false,context("finance-a")));
            assertEquals(0,todos.count(false,context("co-user")));
            var completed=todos.page(1,10,true,context("co-user"));
            assertEquals(1,completed.getTotal());
            assertEquals(coAllocationId,completed.getRecords().get(0).getId());
            assertEquals("agreed",completed.getRecords().get(0).getStatus());
            jdbc.update("UPDATE case_invoice_allocation SET consent_status='agreed',consent_at=NOW() WHERE tenant_id=? AND id IN (?,?)",
                    tenant,leadAllocationId,assistantAllocationId);
            session.clearCache();
            var financeTasks = todos.page(1,10,false,context("finance-a"));
            assertEquals(1,financeTasks.getTotal());
            assertEquals(CaseApplicationRules.INVOICE_TASK_STAGE,financeTasks.getRecords().get(0).getStageCode());
        });
    }

    @Test
    void shouldKeepRoleSpecificApplicationTodosTenantScopedAndRetainOnlyTheActualReviewersDoneEntries() {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String caseId=UUID.randomUUID().toString();
            String otherTenant=UUID.randomUUID().toString();String otherCase=UUID.randomUUID().toString();
            String contractId=UUID.randomUUID().toString(),letterId=UUID.randomUUID().toString(),invoiceId=UUID.randomUUID().toString();
            insertCase(caseId,tenant);insertCase(otherCase,otherTenant);
            insertContractApplication(contractId,caseId,tenant);insertLetter(letterId,caseId,tenant);insertInvoice(invoiceId,caseId,tenant);
            String invoiceAllocationId=UUID.randomUUID().toString();
            insertInvoiceAllocation(invoiceAllocationId,invoiceId,caseId,"lead-user","lead_lawyer","主办律师",
                    new BigDecimal("100.0000"),new BigDecimal("100.00"));
            jdbc.update("UPDATE case_invoice_allocation SET consent_status='agreed' WHERE tenant_id=? AND id=?",tenant,invoiceAllocationId);
            insertContractApplication(UUID.randomUUID().toString(),otherCase,otherTenant);
            insertLetter(UUID.randomUUID().toString(),otherCase,otherTenant);insertInvoice(UUID.randomUUID().toString(),otherCase,otherTenant);
            RequestContext risk=context("risk-a"),riskPeer=context("risk-b"),finance=context("finance-a");

            assertEquals(2,todos.count(false,risk));
            assertEquals(1,todos.count(false,finance));
            var riskTasks=todos.page(1,10,false,risk).getRecords();
            assertEquals(List.of("contract","letter"),riskTasks.stream().map(task -> task.getRequestType()).sorted().toList());
            assertTrue(riskTasks.stream().allMatch(task -> caseId.equals(task.getCaseId()) && task.getId().equals(task.getRequestId())));
            assertEquals("invoice",todos.page(1,10,false,finance).getRecords().get(0).getRequestType());
            assertEquals(0,todos.count(false,context("ordinary")));
            // 非案件成员的风控主管只能通过待审或本人审核历史取得该案件的查看范围。
            assertEquals(caseId,access.require(caseId,risk,false,null).getId());

            jdbc.update("UPDATE case_contract_application SET application_status='approved',reviewer_user_id=?,reviewed_at=NOW(),revision=1 WHERE tenant_id=? AND id=?","risk-a",tenant,contractId);
            jdbc.update("UPDATE case_letter SET letter_status='rejected',reviewer_user_id=?,reviewed_at=NOW(),revision=1 WHERE tenant_id=? AND id=?","risk-a",tenant,letterId);
            jdbc.update("UPDATE case_invoice SET invoice_status='approved',reviewer_user_id=?,reviewed_at=NOW(),revision=1 WHERE tenant_id=? AND id=?","finance-a",tenant,invoiceId);
            session.clearCache();

            assertEquals(0,todos.count(false,risk));assertEquals(2,todos.count(true,risk));
            assertEquals(0,todos.count(true,riskPeer));assertEquals(1,todos.count(true,finance));
            assertEquals(caseId,access.require(caseId,risk,false,null).getId());
            assertThrows(IllegalArgumentException.class,() -> access.require(caseId,riskPeer,false,null));
            assertThrows(IllegalArgumentException.class,() -> access.require(otherCase,risk,false,null));
        });
    }

    @Test
    void shouldOnlyServeTheCurrentElectronicInvoiceToItsLeadLawyer() {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String caseId = UUID.randomUUID().toString();
            String invoiceId = UUID.randomUUID().toString();
            insertCase(caseId, tenant);
            insertInvoice(invoiceId, caseId, tenant);
            insertCaseMember(caseId, "lead", CaseRules.LEAD);
            insertCaseMember(caseId, "co", CaseRules.CO);
            jdbc.update("""
                    INSERT INTO sys_file_relation(id,tenant_id,file_id,biz_type,biz_id,biz_purpose,delete_flag)
                    VALUES(UUID(),?,'old-file','case',?,'invoice',1),(?,?,'new-file','case',?,'invoice',0)
                    """, tenant, caseId, invoiceId, tenant, caseId);
            jdbc.update("UPDATE case_invoice SET invoice_status='issued',file_relation_id=? WHERE tenant_id=? AND id=?",
                    invoiceId, tenant, invoiceId);
            var policy = new CaseInvoiceContentPolicy(jdbc, access, roles);
            assertThrows(IllegalArgumentException.class, () -> policy.requireContentAccess("old-file", context("lead")));
            assertThrows(IllegalArgumentException.class, () -> policy.requireContentAccess("new-file", context("co")));
            assertDoesNotThrow(() -> policy.requireContentAccess("new-file", context("lead")));
        });
    }

    @Test
    void shouldAllowOnlyOneFinanceReviewerToCommitTheSamePendingInvoice() throws Exception {
        String caseId=UUID.randomUUID().toString(),invoiceId=UUID.randomUUID().toString();
        // 并发连接必须能看到种子数据；仅提交本测试专属租户数据，并在 finally 精确清理。
        insertCase(caseId,tenant);insertInvoice(invoiceId,caseId,tenant);
        String allocationId=UUID.randomUUID().toString();
        insertInvoiceAllocation(allocationId,invoiceId,caseId,"lead-user","lead_lawyer","主办律师",
                new BigDecimal("100.0000"),new BigDecimal("100.00"));
        jdbc.update("UPDATE case_invoice_allocation SET consent_status='agreed' WHERE tenant_id=? AND id=?",tenant,allocationId);
        var pool=Executors.newFixedThreadPool(2);var ready=new CountDownLatch(2);var start=new CountDownLatch(1);
        try {
            // 消息动作更新失败时，审核事实、案件版本和日志必须一起回滚。
            doThrow(new IllegalStateException("test-message-failure")).when(notifications)
                    .complete(eq("case_invoice_application"),eq(invoiceId),any());
            assertThrows(IllegalStateException.class,() -> tx.executeWithoutResult(status ->
                    invoices.review(new CaseInvoiceRequest.Review(invoiceId,0L,"approve",null,
                            "INV-ROLLBACK-" + invoiceId,"company",LocalDateTime.of(2026,12,6,10,0)),
                            new MockMultipartFile("file","invoice.pdf","application/pdf",new byte[]{1}),context("finance-a"))));
            assertEquals("pending",jdbc.queryForObject("SELECT invoice_status FROM case_invoice WHERE tenant_id=? AND id=?",String.class,tenant,invoiceId));
            assertEquals(0L,jdbc.queryForObject("SELECT revision FROM case_record WHERE tenant_id=? AND id=?",Long.class,tenant,caseId));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_business_action WHERE tenant_id=? AND related_id=?",Integer.class,tenant,invoiceId));
            reset(notifications);
            var first=pool.submit(() -> reviewConcurrently(invoiceId,"finance-a","approve",ready,start));
            var second=pool.submit(() -> reviewConcurrently(invoiceId,"finance-b","reject",ready,start));
            assertTrue(ready.await(10,TimeUnit.SECONDS));start.countDown();
            var outcomes=List.of(first.get(20,TimeUnit.SECONDS),second.get(20,TimeUnit.SECONDS));
            assertEquals(1,outcomes.stream().filter(Boolean::booleanValue).count());
            Map<String,Object> saved=jdbc.queryForMap("SELECT invoice_status,revision,reviewer_user_id,invoice_number,ticket_type,issued_at FROM case_invoice WHERE tenant_id=? AND id=?",tenant,invoiceId);
            assertEquals(1L,((Number)saved.get("revision")).longValue());
            if ("issued".equals(saved.get("invoice_status"))) {
                assertEquals("INV-CONCURRENT-" + invoiceId,saved.get("invoice_number"));
                assertEquals("company",saved.get("ticket_type"));
                assertNotNull(saved.get("issued_at"));
            } else {
                assertEquals("rejected",saved.get("invoice_status"));
                assertNull(saved.get("invoice_number"));
                assertNull(saved.get("issued_at"));
            }
            String winner=(String)saved.get("reviewer_user_id");
            assertEquals(1,todos.count(true,context(winner)));
            assertEquals(0,todos.count(false,context("finance-a")));
            assertEquals(0,todos.count(true,context(winner.equals("finance-a") ? "finance-b" : "finance-a")));
            verify(notifications,times(1)).complete(eq("case_invoice_application"),eq(invoiceId),any());
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM case_business_action WHERE tenant_id=? AND related_id=?",Integer.class,tenant,invoiceId));
        } finally {
            start.countDown();pool.shutdownNow();pool.awaitTermination(10,TimeUnit.SECONDS);
            jdbc.update("DELETE FROM case_business_action WHERE tenant_id=? AND case_id=?",tenant,caseId);
            jdbc.update("DELETE FROM case_invoice WHERE tenant_id=? AND id=?",tenant,invoiceId);
            jdbc.update("DELETE FROM case_record WHERE tenant_id=? AND id=?",tenant,caseId);
        }
    }

    @Test
    void shouldRoundTripLetterContentDatesAndSeparateDeliverySnapshotsThroughTheRealMapper() {
        String caseId=UUID.randomUUID().toString();
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();insertCase(caseId,tenant);insertHandler(caseId);
            var authorization=new CaseLetterRequest.Content();authorization.setClientName("委托人");
            authorization.setLawFirmName("测试律师事务所");authorization.setLawyerName("律师甲");authorization.setCause("诈骗罪");
            authorization.setAgencyItem("一");authorization.setAgencyAuthority("一般代理");authorization.setCaseStage("first_instance");
            authorization.setIssueDate(LocalDate.of(2026,12,5));authorization.setInvestigationMatter("切换前的隐藏内容");
            var investigation=new CaseLetterRequest.Content();investigation.setRecipientOrganization("调查收函单位");
            investigation.setLawyerName("律师乙");investigation.setInvestigationMatter("调查事项内容");
            investigation.setIssueDate(LocalDate.of(2026,12,5));investigation.setValidUntil(LocalDate.of(2026,12,20));
            investigation.setLawyerPhone("13800138000");
            var request=new CaseLetterRequest.ApplyBatch(caseId,0L,List.of(
                    new CaseLetterRequest.Item("委托书（担任诉讼代理人）",null,authorization,2,"pickup"," 手填取件前台 ",null,null,null,"第一封备注"),
                    new CaseLetterRequest.Item("律师调查专用介绍信",null,investigation,3,"express","不应保存",
                            "快递收件人","13900139000","广东省珠海市香洲区快递地址","第二封备注")));

            var result=letters.applyBatch(request,context("applicant"));
            session.clearCache();
            var mapper=session.getMapper(CaseLetterMapper.class);
            var pickup=mapper.selectById(result.get(0).getId());var express=mapper.selectById(result.get(1).getId());
            assertEquals("委托人",pickup.getClientName());assertEquals("测试律师事务所",pickup.getLawFirmName());
            assertEquals("律师甲",pickup.getLawyerName());assertEquals("诈骗罪",pickup.getCause());
            assertEquals("一",pickup.getAgencyItem());assertEquals("一般代理",pickup.getAgencyAuthority());
            assertEquals("first_instance",pickup.getCaseStage());assertEquals(LocalDate.of(2026,12,5),pickup.getIssueDate());
            assertNull(pickup.getInvestigationMatter());assertEquals(2,pickup.getCopies());assertEquals("pickup",pickup.getDeliveryMethod());
            assertEquals("手填取件前台",pickup.getPickupLocation());assertNull(pickup.getDeliveryRecipientName());
            assertEquals("调查收函单位",express.getRecipientOrganization());assertEquals("调查收函单位",express.getRecipientName());
            assertEquals("调查事项内容",express.getInvestigationMatter());assertEquals(LocalDate.of(2026,12,20),express.getValidUntil());
            assertEquals("13800138000",express.getLawyerPhone());assertEquals(3,express.getCopies());
            assertEquals("express",express.getDeliveryMethod());assertNull(express.getPickupLocation());
            assertEquals("快递收件人",express.getDeliveryRecipientName());assertEquals("13900139000",express.getDeliveryRecipientPhone());
            assertEquals("广东省珠海市香洲区快递地址",express.getDeliveryRecipientAddress());assertEquals("第二封备注",express.getRemark());
            assertEquals(CaseApplicationRules.PENDING,express.getLetterStatus());assertEquals(0L,express.getRevision());
            assertEquals(1L,session.getMapper(CaseRecordMapper.class).selectById(caseId).getRevision());
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM case_business_action WHERE tenant_id=? AND case_id=?",Integer.class,tenant,caseId));
        });
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_letter WHERE tenant_id=? AND case_id=?",Integer.class,tenant,caseId));
    }

    @Test
    void shouldRollbackEveryLetterAndActionWhenSecondBatchNotificationFails() {
        String caseId=UUID.randomUUID().toString();
        // 原案件需在申请事务之外存在，回滚后才能验证其版本和历史都未受影响。
        insertCase(caseId,tenant);insertHandler(caseId);
        var sends=new AtomicInteger();
        doAnswer(call -> {
            if (sends.incrementAndGet()==2) throw new IllegalStateException("test-second-letter-notification-failure");
            return null;
        }).when(notifications).send(any(),eq(CaseApplicationRules.LETTER_BIZ_TYPE),anyString(),anyString(),any());
        var content=new CaseLetterRequest.Content();content.setCustomContent("自定义函件内容");
        var item=new CaseLetterRequest.Item("其他","测试函件",content,1,"pickup","取件前台",null,null,null,null);
        try {
            assertThrows(IllegalStateException.class,() -> tx.executeWithoutResult(status ->
                    letters.applyBatch(new CaseLetterRequest.ApplyBatch(caseId,0L,List.of(item,item)),context("applicant"))));
            session.clearCache();
            assertEquals(2,sends.get());
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_letter WHERE tenant_id=? AND case_id=?",Integer.class,tenant,caseId));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_business_action WHERE tenant_id=? AND case_id=?",Integer.class,tenant,caseId));
            assertEquals(0L,jdbc.queryForObject("SELECT revision FROM case_record WHERE tenant_id=? AND id=?",Long.class,tenant,caseId));
        } finally {
            jdbc.update("DELETE FROM case_business_action WHERE tenant_id=? AND case_id=?",tenant,caseId);
            jdbc.update("DELETE FROM case_letter WHERE tenant_id=? AND case_id=?",tenant,caseId);
            jdbc.update("DELETE FROM case_user_relation WHERE tenant_id=? AND case_id=?",tenant,caseId);
            jdbc.update("DELETE FROM case_record WHERE tenant_id=? AND id=?",tenant,caseId);
        }
    }

    private void insertHandler(String caseId) {
        jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,relation_type) VALUES(UUID(),?,?,'applicant','lead_lawyer')",tenant,caseId);
    }

    private void insertCaseMember(String caseId,String userId,String relationType) {
        jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,relation_type) VALUES(UUID(),?,?,?,?)",
                tenant,caseId,userId,relationType);
    }

    private void insertInvoiceAllocation(String allocationId,String invoiceId,String caseId,String subjectId,
                                         String subjectType,String subjectName,java.math.BigDecimal ratio,
                                         java.math.BigDecimal amount) {
        jdbc.update("""
                INSERT INTO case_invoice_allocation(id,tenant_id,case_id,invoice_id,subject_type,subject_id,
                    subject_name,allocation_ratio,allocation_amount,consent_status,create_time,delete_flag)
                VALUES(?,?,?,?,?,?,?,?,?,'pending',NOW(),0)
                """,allocationId,tenant,caseId,invoiceId,subjectType,subjectId,subjectName,ratio,amount);
    }

    private void assertPersonalAllocationTodo(String userId,String allocationId,String caseId,String invoiceId) {
        var result=todos.page(1,10,false,context(userId));
        assertEquals(1,result.getTotal());
        var task=result.getRecords().get(0);
        assertEquals(allocationId,task.getId());
        assertEquals(caseId,task.getCaseId());
        assertEquals(CaseApplicationRules.INVOICE_ALLOCATION_TASK_STAGE,task.getStageCode());
        assertEquals(CaseApplicationRules.REQUEST_INVOICE,task.getRequestType());
        assertEquals(invoiceId,task.getRequestId());
        assertEquals("pending",task.getStatus());
    }

    private boolean reviewConcurrently(String invoiceId,String user,String result,CountDownLatch ready,CountDownLatch start) throws Exception {
        TenantContextHolder.setCurrentTenantId(tenant);
        try {
            ready.countDown();assertTrue(start.await(10,TimeUnit.SECONDS));
            try {
                CaseInvoiceRequest.Review request = "approve".equals(result)
                        ? new CaseInvoiceRequest.Review(invoiceId,0L,result,"并发审核",
                        "INV-CONCURRENT-" + invoiceId,"company", LocalDateTime.of(2026,12,6,10,30))
                        : new CaseInvoiceRequest.Review(invoiceId,0L,result,"并发审核");
                tx.executeWithoutResult(status -> invoices.review(request,
                        "approve".equals(result) ? new MockMultipartFile("file","invoice.pdf","application/pdf",new byte[]{1}) : null,
                        context(user)));
                return true;
            } catch (IllegalArgumentException stale) {
                return false;
            }
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void insertCase(String id,String tenantId) {
        jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_title,case_type,source_type,case_status,current_stage,revision,create_by) VALUES(?,?,?,'申请审核测试','civil','personal','contract_effective','closing',0,'unrelated')",id,tenantId,id.substring(0,16));
    }

    private void insertContractApplication(String id,String caseId,String tenantId) {
        jdbc.update("INSERT INTO case_contract_application(id,tenant_id,case_id,contract_id,contract_type,template_name,copies,delivery_method,applicant_user_id,applied_at,application_status,revision) VALUES(?,?,?,'formal-a','formal','正式合同',1,'pickup','applicant',NOW(),'pending',0)",id,tenantId,caseId);
    }

    private void insertLetter(String id,String caseId,String tenantId) {
        jdbc.update("INSERT INTO case_letter(id,tenant_id,case_id,letter_type,letter_title,letter_status,applicant_user_id,applied_at,revision) VALUES(?,?,?,'test','测试函件','pending','applicant',NOW(),0)",id,tenantId,caseId);
    }

    private void insertInvoice(String id,String caseId,String tenantId) {
        jdbc.update("INSERT INTO case_invoice(id,tenant_id,case_id,invoice_title,invoice_type,invoice_status,invoice_amount,applicant_user_id,applied_at,revision) VALUES(?,?,?,'测试发票','normal','pending',100,'applicant',NOW(),0)",id,tenantId,caseId);
    }

    private RequestContext context(String user) {
        return RequestContext.builder().tenantId(tenant).userId(user).username(user).build();
    }

    private static Permission permission(String code) {
        var permission=new Permission();permission.setPerms(code);return permission;
    }
}
