package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.constant.CaseFinanceRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseCauseMapper;
import com.lawoffice.casefile.mapper.CaseChangeRecordMapper;
import com.lawoffice.casefile.mapper.CaseNumberSequenceMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.mapper.CaseIntakeInfoMapper;
import com.lawoffice.casefile.mapper.CaseIntakeClientMapper;
import com.lawoffice.casefile.mapper.CaseIntakeFeeMapper;
import com.lawoffice.casefile.mapper.CaseBusinessActionMapper;
import com.lawoffice.casefile.mapper.CaseContractMapper;
import com.lawoffice.casefile.mapper.CaseStageInstanceMapper;
import com.lawoffice.casefile.mapper.CaseOpinionMapper;
import com.lawoffice.casefile.mapper.CaseTodoMapper;
import com.lawoffice.casefile.mapper.CaseFinanceSummaryMapper;
import com.lawoffice.casefile.mapper.CaseFinanceTransactionMapper;
import com.lawoffice.casefile.mapper.CaseInvoiceMapper;
import com.lawoffice.casefile.mapper.CaseInvoiceAllocationMapper;
import com.lawoffice.casefile.mapper.CaseUserRelationMapper;
import com.lawoffice.casefile.req.CaseFinanceRequest;
import com.lawoffice.casefile.service.ICaseFinanceNotificationService;
import com.lawoffice.casefile.service.ICaseInvoiceService;
import com.lawoffice.casefile.req.CaseLifecycleRequest;
import com.lawoffice.casefile.req.CaseContractRequest;
import com.lawoffice.casefile.service.ICaseRiskNotificationService;
import com.lawoffice.casefile.service.ICaseFileService;
import com.lawoffice.casefile.req.CaseRequest.Change;
import com.lawoffice.casefile.req.CaseRequest.Cause;
import com.lawoffice.framework.exception.PermissionDeniedException;
import com.lawoffice.casefile.req.CaseRequest.Draft;
import com.lawoffice.casefile.req.CaseRequest.Party;
import com.lawoffice.casefile.req.CaseIntakeRequest;
import com.lawoffice.casefile.service.impl.*;
import com.lawoffice.casefile.vo.CaseRecordVO;
import com.lawoffice.framework.config.MybatisPlusConfig;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.config.TenantLineHandlerImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.framework.dto.BaseDTO;
import com.lawoffice.system.entity.SysFiles;
import com.lawoffice.system.mapper.SysFileRelationMapper;
import com.lawoffice.system.mapper.SysFilesMapper;
import com.lawoffice.system.service.impl.SysFilesServiceImpl;
import com.lawoffice.system.service.impl.SysFileMetadataServiceImpl;
import com.lawoffice.util.MinioUtils;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.service.impl.UserServiceImpl;
import com.lawoffice.system.mapper.DepartRoleUserMapper;
import com.lawoffice.system.mapper.RoleMapper;
import com.lawoffice.system.mapper.UserRoleMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 通过 CASE_TEST_JDBC_URL 指定已执行基础和案件 DDL 的 MySQL 测试库。每个场景在事务内回滚。 */
class CasePersistenceIT {
    private final String tenant = UUID.randomUUID().toString();
    private final RequestContext ctx = RequestContext.builder().tenantId(tenant).userId("tester").username("tester").build();
    private final IUserService users = mock(IUserService.class);
    private TransactionTemplate tx;
    private JdbcTemplate jdbc;
    private SqlSessionTemplate session;
    private CaseRecordMapper records;
    private CaseAccessServiceImpl access;
    private CaseManagementImpl cases;
    private CaseIntakeServiceImpl intake;

    @BeforeEach
    void connect() throws Exception {
        var url = System.getenv("CASE_TEST_JDBC_URL");
        assertNotNull(url, "请配置 CASE_TEST_JDBC_URL 指向测试数据库");
        var ds = new DriverManagerDataSource(url, System.getenv("CASE_TEST_DB_USER"), System.getenv("CASE_TEST_DB_PASSWORD"));
        var config = new MybatisConfiguration();
        config.addMapper(CaseRecordMapper.class);
        config.addMapper(UserRoleMapper.class);
        config.addMapper(RoleMapper.class);
        config.addMapper(DepartRoleUserMapper.class);
        config.addMapper(SysFileRelationMapper.class);
        config.addMapper(SysFilesMapper.class);
        config.addMapper(CaseCauseMapper.class);
        config.addMapper(CaseChangeRecordMapper.class);
        config.addMapper(CaseNumberSequenceMapper.class);
        config.addMapper(CaseIntakeInfoMapper.class);
        config.addMapper(CaseIntakeClientMapper.class);
        config.addMapper(CaseIntakeFeeMapper.class);
        config.addMapper(CaseBusinessActionMapper.class);
        config.addMapper(CaseContractMapper.class);
        config.addMapper(CaseStageInstanceMapper.class);
        config.addMapper(CaseOpinionMapper.class);
        config.addMapper(CaseTodoMapper.class);
        config.addMapper(CaseFinanceSummaryMapper.class);
        config.addMapper(CaseFinanceTransactionMapper.class);
        config.addMapper(CaseInvoiceMapper.class);
        var plugins = new MybatisPlusConfig();
        ReflectionTestUtils.setField(plugins, "tenantLineHandler", new TenantLineHandlerImpl());
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setConfiguration(config);
        factory.setPlugins(plugins.mybatisPlusInterceptor());
        session = new SqlSessionTemplate(factory.getObject());
        jdbc = new JdbcTemplate(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        records = session.getMapper(CaseRecordMapper.class);
        access = new CaseAccessServiceImpl(records, users, jdbc, new CaseReviewAccessServiceImpl(jdbc));
        cases = new CaseManagementImpl(records, session.getMapper(CaseCauseMapper.class),
                new CaseNumberServiceImpl(session.getMapper(CaseNumberSequenceMapper.class)), access,
                new CaseRelationsImpl(jdbc, new NamedParameterJdbcTemplate(ds)),
                session.getMapper(CaseChangeRecordMapper.class), new ObjectMapper().findAndRegisterModules(), jdbc,new CasePageServiceImpl(records,access,jdbc));
        intake = new CaseIntakeServiceImpl(access, new CaseRelationsImpl(jdbc, new NamedParameterJdbcTemplate(ds)),
                records, session.getMapper(CaseIntakeInfoMapper.class),
                session.getMapper(CaseIntakeClientMapper.class), session.getMapper(CaseIntakeFeeMapper.class),
                session.getMapper(CaseChangeRecordMapper.class), jdbc, new ObjectMapper().findAndRegisterModules());
        TenantContextHolder.setCurrentTenantId(tenant);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void actionLogOnlyResolvesActiveFinancialTransactionsFromItsCaseAndTenant() {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String caseId = UUID.randomUUID().toString();
            String otherTenant = UUID.randomUUID().toString();
            String otherCase = UUID.randomUUID().toString();
            String insertTransaction = """
                    INSERT INTO case_finance_transaction
                      (id,tenant_id,case_id,transaction_type,transaction_status,amount,applicant_user_id,delete_flag)
                    VALUES (?,?,?,?,'confirmed',1,'tester',?)
                    """;
            String insertAction = """
                    INSERT INTO case_business_action
                      (id,tenant_id,case_id,stage_code,action_code,action_status,related_type,related_id,
                       operator_user_id,operated_at,remark,delete_flag)
                    VALUES (UUID(),?,?,'closing',?,'completed',?,?,'tester',NOW(),?,0)
                    """;
            for (String type : List.of("receipt", "refund", "invoice_void", "invoice_refund", "reserve_payment")) {
                String id = UUID.randomUUID().toString();
                jdbc.update(insertTransaction, id, tenant, caseId, type, 0);
                // 早期费用日志未标注关联类型，关联流水仍能明确识别收费。
                String relatedType = type.equals("receipt") ? null : "finance_transaction";
                jdbc.update(insertAction, tenant, caseId, "receipt_record", relatedType, id, type);
            }
            String foreignId = UUID.randomUUID().toString();
            String otherCaseId = UUID.randomUUID().toString();
            String deletedId = UUID.randomUUID().toString();
            jdbc.update(insertTransaction, foreignId, otherTenant, caseId, "refund", 0);
            jdbc.update(insertTransaction, otherCaseId, tenant, otherCase, "refund", 0);
            jdbc.update(insertTransaction, deletedId, tenant, caseId, "refund", 1);
            for (String id : List.of(foreignId, otherCaseId, deletedId)) {
                jdbc.update(insertAction, tenant, caseId, "receipt_record", "finance_transaction", id, "unresolved");
            }
            String sharedId = UUID.randomUUID().toString();
            jdbc.update(insertTransaction, sharedId, tenant, caseId, "refund", 0);
            jdbc.update(insertAction, tenant, caseId, "receipt_record", "invoice", sharedId, "unresolved");
            jdbc.update(insertAction, tenant, caseId, "invoice_apply", "finance_transaction", sharedId, "unresolved");
            jdbc.update(insertAction, tenant, otherCase, "receipt_record", "finance_transaction", otherCaseId, "otherCase");

            var log = session.getMapper(CaseBusinessActionMapper.class).selectActionRecords(tenant, caseId);
            assertEquals(10, log.size());
            for (var entry : log) {
                assertEquals("completed", entry.getActionStatus());
                if ("unresolved".equals(entry.getRemark())) assertNull(entry.getTransactionType());
                else assertEquals(entry.getRemark(), entry.getTransactionType());
            }
        });
    }

    @Test
    void shouldSaveMaskedDraftClearOptionalFieldsAndRejectStaleRevision() {
        grant(CaseRules.EDIT);
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String causeId = insertCause("civil", "合同纠纷");
            var client = new Party(null, "entrusting", "person", "测试委托人", "id_card",
                    "11010519491231002X", null);
            var opponent = new Party(null, "relative_opponent", "person", "测试相对方", "other", null, null);
            var draft = new Draft(null, null, "civil", "客户端填写名称不生效", "personal", null, null,
                    causeId, null, null, null, "备注", List.of(), List.of(client, opponent),"won",false);
            var detail = cases.save(draft, ctx);
            var saved = (CaseRecordVO) detail.get("record");
            int year = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).getYear();
            assertEquals("【" + year + "】粤敬德民字第0001号", saved.getCaseNo());
            assertEquals("测试委托人与测试相对方合同纠纷案", saved.getCaseTitle());
            assertEquals("won",saved.getBidStatus());assertEquals(false,saved.getInternalProject());
            assertTrue(detail.get("parties").toString().contains("****002X"));
            assertFalse(cases.history(saved.getId(),ctx).toString().contains("11010519491231002X"));
            String clientId = jdbc.queryForObject("SELECT party_id FROM case_party_relation "
                    + "WHERE tenant_id=? AND case_id=? AND relation_type='entrusting' AND delete_flag=0",
                    String.class, tenant, saved.getId());
            String opponentId = jdbc.queryForObject("SELECT party_id FROM case_party_relation "
                    + "WHERE tenant_id=? AND case_id=? AND relation_type='relative_opponent' AND delete_flag=0",
                    String.class, tenant, saved.getId());
            var edit = new Draft(saved.getId(), saved.getRevision(), "civil", "新的客户端名称仍不生效", "personal",
                    null, null, causeId, null, null, null, null, List.of(), List.of(
                    new Party(clientId, "entrusting", "person", "测试委托人", "id_card", null, null),
                    new Party(opponentId, "relative_opponent", "person", "测试相对方", "other", null, null)));
            cases.save(edit, ctx);
            assertNull(records.selectById(saved.getId()).getRemark());
            assertNull(records.selectById(saved.getId()).getBidStatus());assertNull(records.selectById(saved.getId()).getInternalProject());
            assertThrows(IllegalArgumentException.class, () -> cases.save(edit,ctx));
            cases.delete(new Change(saved.getId(),2L),ctx);
            assertThrows(IllegalArgumentException.class, () -> cases.detail(saved.getId(),ctx));
            assertEquals(saved.getCaseNo(), jdbc.queryForObject(
                    "SELECT case_no FROM case_record WHERE id=? AND tenant_id=?", String.class, saved.getId(), tenant));
            var next = cases.save(new Draft(null, null, "civil", "删除后新建", "personal", null, null, causeId,
                    null, null, null, null, List.of(), List.of(
                    new Party(null, "entrusting", "company", "测试委托人甲", null, null, null),
                    new Party(null, "relative_opponent", "company", "测试相对方甲", null, null, null))), ctx);
            assertEquals("【" + year + "】粤敬德民字第0002号",
                    ((CaseRecordVO) next.get("record")).getCaseNo());
            assertEquals("测试委托人甲与测试相对方甲合同纠纷案",
                    ((CaseRecordVO) next.get("record")).getCaseTitle());
        });
    }

    @Test
    void shouldRequirePartiesAndCauseAndRejectInvalidIdentityNumbers() {
        grant(CaseRules.EDIT);
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String causeId = insertCause("civil", "合同纠纷");
            var client = new Party(null, "entrusting", "person", "测试委托人", "id_card",
                    "110105194912310021", null);
            var opponent = new Party(null, "relative_opponent", "company", "测试相对方", null, null, null);
            var invalidIdentity = new Draft(null, null, "civil", null, "personal", null, null,
                    causeId, null, null, null, null, List.of(), List.of(client, opponent));
            assertThrows(IllegalArgumentException.class, () -> cases.save(invalidIdentity, ctx));

            var missingOpponent = new Draft(null, null, "civil", null, "personal", null, null,
                    causeId, null, null, null, null, List.of(), List.of(
                    new Party(null, "entrusting", "company", "测试委托人", null, null, null)));
            assertThrows(IllegalArgumentException.class, () -> cases.save(missingOpponent, ctx));

            var missingClient = new Draft(null, null, "civil", null, "personal", null, null,
                    causeId, null, null, null, null, List.of(), List.of(opponent));
            assertThrows(IllegalArgumentException.class, () -> cases.save(missingClient, ctx));

            var missingCause = new Draft(null, null, "civil", null, "personal", null, null,
                    null, null, null, null, null, List.of(), List.of(
                    new Party(null, "entrusting", "company", "测试委托人", null, null, null), opponent));
            assertThrows(IllegalArgumentException.class, () -> cases.save(missingCause, ctx));
        });
    }

    @Test
    void shouldGenerateTitlesForEachCaseNameRule() {
        grant(CaseRules.EDIT);
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            Map<String, String> causeIds = new HashMap<>();
            causeIds.put("civil", insertCause("civil", "买卖合同纠纷"));
            causeIds.put("criminal", insertCause("criminal", "盗窃罪"));
            causeIds.put("administrative", insertCause("administrative", "行政处罚纠纷"));
            causeIds.put("arbitration", insertCause("arbitration", "劳动仲裁"));
            String projectTypeId = insertCause(CaseRules.PROJECT, "法律尽调");
            List<Party> parties = List.of(
                    new Party(null, "entrusting", "company", "甲方", null, null, null),
                    new Party(null, "relative_opponent", "company", "乙方", null, null, null));
            List<Party> criminalParties = List.of(
                    new Party(null, "entrusting", "company", "甲方", null, null, null),
                    new Party(null, "relative_opponent", "company", "乙方", null, null, null),
                    new Party(null, "criminal_suspect", "person", "丙方", "other", null, null));

            for (Map.Entry<String, String> entry : Map.of(
                    "civil", "甲方与乙方买卖合同纠纷案",
                    "criminal", "丙方涉嫌“盗窃罪”",
                    "administrative", "甲方与乙方行政处罚纠纷",
                    "arbitration", "甲方与乙方劳动仲裁").entrySet()) {
                String caseType = entry.getKey();
                var draft = new Draft(null, null, caseType, "客户端名称", "personal", null, null,
                        causeIds.get(caseType), "criminal".equals(caseType) ? "defense" : null,
                        null, null, null, List.of(), "criminal".equals(caseType) ? criminalParties : parties);
                assertEquals(entry.getValue(), ((CaseRecordVO) cases.save(draft, ctx).get("record")).getCaseTitle());
            }

            var legalAdviser = new Draft(null, null, "legal_adviser", null, "personal", null, null,
                    null, null, null, null, null, List.of(), parties);
            assertEquals("甲方法律顾问", ((CaseRecordVO) cases.save(legalAdviser, ctx).get("record")).getCaseTitle());

            var nonLitigation = new Draft(null, null, "non_litigation", null, "personal", null, null,
                    null, null, projectTypeId, "年度法律顾问项目", null, List.of(), parties);
            assertEquals("年度法律顾问项目",
                    ((CaseRecordVO) cases.save(nonLitigation, ctx).get("record")).getCaseTitle());

            var bidEntry = new Draft(null, null, "bid_entry", null, "personal", null, null,
                    null, null, null, "政府采购项目", null, List.of(), parties);
            assertEquals("政府采购项目", ((CaseRecordVO) cases.save(bidEntry, ctx).get("record")).getCaseTitle());
        });
    }

    private String insertCause(String category, String name) {
        String id = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO case_cause(id,tenant_id,parent_id,cause_code,cause_name,cause_category,level,"
                        + "sort_order,status,create_by,create_time) VALUES(?,?,'0',?,?,?,1,0,'enabled','tester',NOW())",
                id, tenant, UUID.randomUUID().toString(), name, category);
        return id;
    }

    @Test
    void shouldCountVisibleCasesBeforeTypeFilterAndMatchEntrustingParty() {
        grant(CaseRules.VIEW);
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String civil = seedListCase("civil", "owner", tenant);
            seedListCase("criminal", "tester", tenant);
            seedListCase("civil", "another", tenant);
            seedListCase("civil", "tester", UUID.randomUUID().toString());
            jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,user_name_snapshot,relation_type) "
                    + "VALUES(UUID(),?,?,'tester','主办甲','lead_lawyer')", tenant, civil);
            String entrustingParty=UUID.randomUUID().toString();
            jdbc.update("INSERT INTO case_party(id,tenant_id,case_id,party_type,party_name) VALUES(?,?,?,'company','委托甲')",entrustingParty,tenant,civil);
            jdbc.update("INSERT INTO case_party_relation(id,tenant_id,case_id,party_id,relation_type,relation_name_snapshot) "
                    + "VALUES(UUID(),?,?,?,'entrusting','委托甲')", tenant, civil,entrustingParty);
            var filtered = cases.page(new com.lawoffice.casefile.req.CaseRequest.Page(
                    1, 1, null, "civil", null, "all", null, "updated", false), ctx);
            assertEquals(1L, filtered.getTotal());
            assertEquals(java.util.Map.of("civil", 1L, "criminal", 1L), filtered.getTypeCounts());
            assertEquals("主办甲", filtered.getRecords().get(0).getLeadLawyerName());
            assertEquals("委托甲", filtered.getRecords().get(0).getEntrustingNames());
            var lead = cases.page(new com.lawoffice.casefile.req.CaseRequest.Page(
                    1, 1, "委托甲", null, null, "lead_lawyer", null, "created", true), ctx);
            assertEquals(java.util.Map.of("civil", 1L), lead.getTypeCounts());
            assertEquals(civil, lead.getRecords().get(0).getId());
            assertEquals(0L, cases.page(new com.lawoffice.casefile.req.CaseRequest.Page(
                    1, 1, "委托甲", null, null, "co_lawyer", null, "updated", false), ctx).getTotal());
        });
    }

    private String seedListCase(String type, String creator, String tenantId) {
        String id = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_title,case_type,source_type,case_status,create_by) "
                + "VALUES(?,?,?,?,?,'personal','draft',?)", id, tenantId, id.substring(0, 16), "测试案件", type, creator);
        return id;
    }

    @Test
    void shouldSaveIntakeDetailsAtomicallyWhileKeepingDraftAndLinkThreeDetailsToTheCase() {
        grant(CaseRules.EDIT);
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String causeId=insertCause("civil","合同纠纷");
            var draft=new Draft(null,null,"civil",null,"personal",null,null,causeId,null,null,null,null,
                    List.of(),List.of(new Party(null,"entrusting","company","委托客户",null,null,"AB123456"),
                    new Party(null,"relative_opponent","company","相对方",null,null,"CD654321")));
            var saved=(CaseRecordVO)cases.save(draft,ctx).get("record");
            String leadUserId=UUID.randomUUID().toString();
            jdbc.update("INSERT INTO sys_user(id,username,status,delete_flag) VALUES(?,?,1,0)",leadUserId,leadUserId);
            jdbc.update("INSERT INTO sys_user_tenant(id,user_id,tenant_id,status,delete_flag) VALUES(?,?,?,'1',0)",
                    UUID.randomUUID().toString(),leadUserId,tenant);
            jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,relation_type) "
                    + "VALUES(?,?,?,?,?)",UUID.randomUUID().toString(),tenant,saved.getId(),leadUserId,CaseRules.LEAD);
            String clientPartyId=jdbc.queryForObject("SELECT party_id FROM case_party_relation WHERE tenant_id=? "
                    + "AND case_id=? AND relation_type='entrusting' AND delete_flag=0",String.class,tenant,saved.getId());
            var request=new CaseIntakeRequest.Save(saved.getId(),saved.getRevision(),
                    new CaseIntakeRequest.CaseInfo(List.of("first_instance"),null,true,"测试法院","案件基本情况","  美国、日本  "),
                    new CaseIntakeRequest.ClientInfo(clientPartyId,"13800000000",null,"联系地址"),
                    new CaseIntakeRequest.FeeInfo("risk_agency",new java.math.BigDecimal("1000.00"),
                            new java.math.BigDecimal("500.00"),null));

            var result=intake.save(request,ctx);
            assertEquals(CaseRules.DRAFT,result.getCaseStatus());
            assertEquals(saved.getRevision()+1,result.getRevision());
            assertNotNull(result.getReceivedAt());
            assertEquals("美国、日本",result.getCaseInfo().getOverseasCountries());
            assertEquals("美国、日本",jdbc.queryForObject("SELECT overseas_countries FROM case_intake_info WHERE tenant_id=? AND case_id=? AND delete_flag=0",String.class,tenant,saved.getId()));
            var firstReceivedAt=result.getReceivedAt();
            result=intake.save(new CaseIntakeRequest.Save(saved.getId(),result.getRevision(),
                    new CaseIntakeRequest.CaseInfo(List.of("first_instance"),null,false,"测试法院","案件基本情况","美国、日本"),
                    request.clientInfo(),new CaseIntakeRequest.FeeInfo("semi_risk_agency",request.feeInfo().targetAmount(),request.feeInfo().cumulativeReceivable(),null)),ctx);
            assertNull(result.getCaseInfo().getOverseasCountries());assertEquals(firstReceivedAt,result.getReceivedAt());
            assertNull(jdbc.queryForObject("SELECT overseas_countries FROM case_intake_info WHERE tenant_id=? AND case_id=? AND delete_flag=0",String.class,tenant,saved.getId()));
            assertEquals("委托客户",result.getClientInfo().getClientName());
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM case_intake_info WHERE tenant_id=? AND case_id=? "
                    + "AND delete_flag=0",Integer.class,tenant,saved.getId()));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM case_intake_client WHERE tenant_id=? AND case_id=? "
                    + "AND delete_flag=0",Integer.class,tenant,saved.getId()));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM case_intake_fee WHERE tenant_id=? AND case_id=? "
                    + "AND delete_flag=0",Integer.class,tenant,saved.getId()));
            assertFalse(cases.history(saved.getId(),ctx).toString().contains("13800000000"));
            assertTrue(intake.isReadyForSubmission(records.selectById(saved.getId())));
            assertRejectedIntakeCanBeSavedAndResubmitted(saved.getId(),result.getRevision(),request);
            jdbc.update("UPDATE sys_user_tenant SET status='8' WHERE tenant_id=? AND user_id=?",tenant,leadUserId);
            assertFalse(intake.isReadyForSubmission(records.selectById(saved.getId())));
            jdbc.update("UPDATE sys_user_tenant SET status='1' WHERE tenant_id=? AND user_id=?",tenant,leadUserId);
            jdbc.update("UPDATE case_party_relation SET delete_flag=1 WHERE tenant_id=? AND case_id=? AND party_id=?",
                    tenant,saved.getId(),clientPartyId);
            assertFalse(intake.isReadyForSubmission(records.selectById(saved.getId())));
        });
    }

    /** 真实 MySQL 上验证收案退回后继续保存资料，再生成新尝试，不覆盖已退回的审核历史。 */
    private void assertRejectedIntakeCanBeSavedAndResubmitted(String caseId,long revision,CaseIntakeRequest.Save input) {
        String reviewer=UUID.randomUUID().toString();
        insertRiskReviewer(reviewer,tenant);
        var reviewCtx=RequestContext.builder().tenantId(tenant).userId(reviewer).username(reviewer).build();
        var permission=new Permission();permission.setPerms(CaseRules.VIEW);
        when(users.getUserPermissionsInCurrentTenant(reviewer)).thenReturn(List.of(permission));
        var notifications=mock(ICaseRiskNotificationService.class);
        var lifecycle=new CaseLifecycleServiceImpl(access,intake,records,session.getMapper(CaseStageInstanceMapper.class),
                session.getMapper(CaseBusinessActionMapper.class),session.getMapper(CaseContractMapper.class),jdbc,
                session.getMapper(CaseOpinionMapper.class),new CaseReviewAccessServiceImpl(jdbc),notifications,mock(ICaseFileService.class));
        var submitted=lifecycle.action(new CaseLifecycleRequest.Action(caseId,revision,"intake_submit",null,null,null,null),ctx);
        assertEquals(CaseRules.REVIEW,submitted.getCaseStatus());
        var rejected=lifecycle.review(new CaseLifecycleRequest.Review(caseId,submitted.getRevision(),"reject","补充收案资料"),reviewCtx);
        assertEquals(CaseRules.INTAKE_REJECTED,rejected.getCaseStatus());
        var saved=intake.save(new CaseIntakeRequest.Save(caseId,rejected.getRevision(),input.caseInfo(),input.clientInfo(),input.feeInfo()),ctx);
        assertEquals(CaseRules.INTAKE_REJECTED,saved.getCaseStatus());
        var resubmitted=lifecycle.action(new CaseLifecycleRequest.Action(caseId,saved.getRevision(),"intake_submit",null,null,null,null),ctx);
        assertEquals(CaseRules.REVIEW,resubmitted.getCaseStatus());
        assertEquals(List.of("rejected","pending"),jdbc.queryForList("SELECT stage_status FROM case_stage_instance "
                + "WHERE tenant_id=? AND case_id=? ORDER BY attempt_no",String.class,tenant,caseId));
        assertEquals(2,jdbc.queryForObject("SELECT MAX(attempt_no) FROM case_stage_instance WHERE tenant_id=? AND case_id=?",
                Integer.class,tenant,caseId));
        verify(notifications,times(2)).send(any(),any(),eq(ctx));
    }

    @Test
    void shouldKeepCaseFilesOnAuthorizedBusinessEndpoints() {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String fileId = UUID.randomUUID().toString();
            String relationId = UUID.randomUUID().toString();
            var files = new SysFilesServiceImpl(session.getMapper(SysFileRelationMapper.class), null, null, null);
            ReflectionTestUtils.setField(files,"baseMapper",session.getMapper(SysFilesMapper.class));
            jdbc.update("INSERT INTO sys_files(id,tenant_id,file_name,create_by,create_time) VALUES(?,?,'sample.pdf','tester',NOW())",
                    fileId, tenant);
            jdbc.update("INSERT INTO sys_file_relation(id,tenant_id,file_id,biz_type,biz_id,biz_purpose) VALUES(?,?,?,'case','sample','contract')",
                    relationId, tenant, fileId);
            var file = files.listFilesByBiz("case","sample").get(0);
            assertEquals(relationId,file.getRelationId());
            assertEquals("contract",file.getBizPurpose());
            assertEquals("tester",file.getCreateBy());
            assertNotNull(file.getCreateTime());
            assertThrows(IllegalArgumentException.class, () -> files.checkFileOwner(fileId,"tester"));
            assertThrows(IllegalArgumentException.class, () -> files.unbindGenericFile("tester",relationId));
            var list = files.list(new BaseDTO<SysFiles>());
            assertEquals(200,list.getCode());
            assertTrue(list.getData().isEmpty());
        });
    }

    @Test
    void shouldRecognizeOnlyCurrentTenantAndPlatformAdministrators() {
        var service = new UserServiceImpl();
        ReflectionTestUtils.setField(service, "userRoleMapper", session.getMapper(UserRoleMapper.class));
        ReflectionTestUtils.setField(service, "roleMapper", session.getMapper(RoleMapper.class));
        ReflectionTestUtils.setField(service, "departRoleUserMapper", session.getMapper(DepartRoleUserMapper.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            String admin = UUID.randomUUID().toString();
            jdbc.update("INSERT INTO sys_role(id,tenant_id,role_code) VALUES(?,?,?)", admin, tenant, "ADMIN_" + tenant);
            jdbc.update("INSERT INTO sys_user_role(id,tenant_id,user_id,role_id) VALUES(UUID(),?,?,?)", tenant, admin, admin);
            assertTrue(service.isCurrentTenantAdministrator(admin));
            String otherTenant = UUID.randomUUID().toString();
            TenantContextHolder.setCurrentTenantId(otherTenant);
            assertFalse(service.isCurrentTenantAdministrator(admin));
            assertEquals(otherTenant, TenantContextHolder.getCurrentTenantId());

            jdbc.update("INSERT INTO sys_role(id,tenant_id,role_code) VALUES(UUID(),'0','ADMIN') "
                    + "ON DUPLICATE KEY UPDATE role_code='ADMIN'");
            jdbc.update("INSERT INTO sys_user_role(id,tenant_id,user_id,role_id) "
                    + "SELECT UUID(),'0',?,id FROM sys_role WHERE tenant_id='0' AND role_code='ADMIN'", admin);
            session.clearCache();
            assertTrue(service.isCurrentTenantAdministrator(admin));
            assertEquals(otherTenant, TenantContextHolder.getCurrentTenantId());
        });
    }

    @Test
    void shouldScopeCatalogReadsAndEditsToAssignedDirectory() {
        var service = new CaseCauseManagementImpl(users, session.getMapper(CaseCauseMapper.class), jdbc,
                new NamedParameterJdbcTemplate(jdbc));
        tx.executeWithoutResult(transaction -> {
            transaction.setRollbackOnly();
            var cause = new Cause(null, "0", "C1", "合同纠纷", "civil", "enabled", 0);
            var project = new Cause(null, "0", "P1", "法律尽调", CaseRules.PROJECT, "enabled", 0);
            grant(CaseRules.CAUSE_EDIT);
            String causeId = (String) service.save(cause, ctx).get("id");
            assertThrows(PermissionDeniedException.class, () -> service.save(project, ctx));

            grant(CaseRules.PROJECT_TYPE_EDIT);
            String projectId = (String) service.save(project, ctx).get("id");
            assertEquals(List.of(projectId), service.list(null, ctx).stream().map(row -> row.get("id")).toList());
            assertThrows(PermissionDeniedException.class, () -> service.delete(causeId, ctx));
            var reclassified = new Cause(causeId, "0", "C1", "改名", CaseRules.PROJECT, "enabled", 0);
            assertThrows(IllegalArgumentException.class, () -> service.save(reclassified, ctx));

            grant(CaseRules.CAUSE_VIEW);
            assertEquals(1, service.list(null, ctx).size());
            assertThrows(PermissionDeniedException.class, () -> service.list(CaseRules.PROJECT, ctx));
            assertThrows(PermissionDeniedException.class, () -> service.delete(causeId, ctx));
            grant(CaseRules.EDIT);
            assertEquals(2, service.list(null, ctx).size());
            assertThrows(PermissionDeniedException.class, () -> service.save(cause, ctx));
            grant(CaseRules.CAUSE_EDIT);
            service.delete(causeId, ctx);
            assertTrue(service.list("civil", ctx).isEmpty());
        });
    }

    private void grant(String code) {
        var permission = new Permission();
        permission.setPerms(code);
        when(users.getUserPermissionsInCurrentTenant(ctx.getUserId())).thenReturn(List.of(permission));
    }

    @Test
    void shouldPersistAndClearLawyerInsightWithVersionAndSubmissionLocks() {
        grant(CaseRules.EDIT);
        var caseFiles=new CaseFileServiceImpl(access,mock(ISysFilesService.class),
                session.getMapper(SysFileRelationMapper.class),users,new CaseNumberServiceImpl(session.getMapper(CaseNumberSequenceMapper.class)));
        var lifecycle=new CaseLifecycleServiceImpl(access,intake,records,session.getMapper(CaseStageInstanceMapper.class),
                session.getMapper(CaseBusinessActionMapper.class),session.getMapper(CaseContractMapper.class),jdbc,
                session.getMapper(CaseOpinionMapper.class),new CaseReviewAccessServiceImpl(jdbc),
                mock(ICaseRiskNotificationService.class),caseFiles);
        tx.executeWithoutResult(transaction -> {
            transaction.setRollbackOnly();
            String caseId=UUID.randomUUID().toString();
            jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_title,case_type,source_type,case_status,current_stage,revision,create_by) "
                    + "VALUES(?,?,?,'结案心得测试','civil','personal','contract_effective','closing',7,'tester')",caseId,tenant,caseId.substring(0,16));
            jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,relation_type) VALUES(UUID(),?,?,'tester','lead_lawyer')",tenant,caseId);

            var saved=lifecycle.saveInsight(new CaseLifecycleRequest.InsightSave(caseId,7L,"律师心得"),ctx);
            assertEquals(8L,saved.getRevision());assertTrue(saved.isCanEditClosureMaterials());
            assertEquals("律师心得",jdbc.queryForObject("SELECT lawyer_insight FROM case_record WHERE id=? AND tenant_id=?",String.class,caseId,tenant));
            assertThrows(IllegalArgumentException.class,
                    () -> lifecycle.saveInsight(new CaseLifecycleRequest.InsightSave(caseId,7L,"旧版本"),ctx));
            var cleared=lifecycle.saveInsight(new CaseLifecycleRequest.InsightSave(caseId,8L,""),ctx);
            assertEquals(9L,cleared.getRevision());assertNull(cleared.getLawyerInsight());
            assertNull(jdbc.queryForObject("SELECT lawyer_insight FROM case_record WHERE id=? AND tenant_id=?",String.class,caseId,tenant));

            var submitted=lifecycle.action(new CaseLifecycleRequest.Action(caseId,9L,CaseRules.ACTION_CLOSURE_SUBMIT,null,null,null,null),ctx);
            assertEquals(CaseRules.CLOSE_RISK_PENDING,submitted.getCaseStatus());
            assertFalse(submitted.isCanEditClosureMaterials());
            assertThrows(IllegalArgumentException.class,
                    () -> lifecycle.saveInsight(new CaseLifecycleRequest.InsightSave(caseId,submitted.getRevision(),"提交后修改"),ctx));
        });
    }

    @Test
    void shouldIsolateRiskRecipientsAndPersistReviewAndOpinionsInOneRollbackBoundary() {
        String caseId=UUID.randomUUID().toString();
        String reviewerId=UUID.randomUUID().toString();
        var reviewCtx=RequestContext.builder().tenantId(tenant).userId(reviewerId).username(reviewerId).build();
        var permission=new Permission();permission.setPerms(CaseRules.VIEW);
        when(users.getUserPermissionsInCurrentTenant(reviewerId)).thenReturn(List.of(permission));
        var reviewAccess=new CaseReviewAccessServiceImpl(jdbc);
        var lifecycle=new CaseLifecycleServiceImpl(access,intake,records,session.getMapper(CaseStageInstanceMapper.class),
                session.getMapper(CaseBusinessActionMapper.class),session.getMapper(CaseContractMapper.class),jdbc,
                session.getMapper(CaseOpinionMapper.class),reviewAccess,mock(ICaseRiskNotificationService.class),mock(ICaseFileService.class));
        var todos=new CaseTodoServiceImpl(access,reviewAccess,session.getMapper(CaseTodoMapper.class));
        tx.executeWithoutResult(transaction -> {
            transaction.setRollbackOnly();
            insertRiskReviewer(reviewerId,tenant);
            insertRiskReviewer(UUID.randomUUID().toString(),UUID.randomUUID().toString());
            assertEquals(List.of(reviewerId),reviewAccess.riskReviewerIds(reviewCtx));
            assertTrue(reviewAccess.isRiskManager(reviewCtx));
            assertFalse(reviewAccess.isFinanceManager(reviewCtx));
            jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_title,case_type,source_type,case_status,current_stage,revision,create_by) "
                    + "VALUES(?,?,?,'风控测试案件','civil','personal','risk_review','intake',7,'creator')",caseId,tenant,caseId.substring(0,16));
            String stageId=UUID.randomUUID().toString();
            jdbc.update("INSERT INTO case_stage_instance(id,tenant_id,case_id,stage_code,attempt_no,stage_status,revision) "
                    + "VALUES(?,?,?,'intake',1,'pending',0)",stageId,tenant,caseId);
            assertEquals(1,todos.count(false,reviewCtx));
            assertEquals(stageId,todos.page(1,10,false,reviewCtx).getRecords().get(0).getId());

            var result=lifecycle.review(new CaseLifecycleRequest.Review(caseId,7L,"approve","风险审核完成"),reviewCtx);

            assertEquals(CaseRules.INTAKE_APPROVED,result.getCaseStatus());
            assertEquals("approved",jdbc.queryForObject("SELECT stage_status FROM case_stage_instance WHERE id=?",String.class,stageId));
            assertEquals("风险审核完成",jdbc.queryForObject("SELECT opinion FROM case_opinion WHERE tenant_id=? AND case_id=? AND opinion_type='risk'",
                    String.class,tenant,caseId));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM case_business_action WHERE tenant_id=? AND case_id=? AND action_code='intake_approve'",
                    Integer.class,tenant,caseId));
            session.clearCache();
            assertEquals(0,todos.count(false,reviewCtx));
            assertEquals(1,todos.count(true,reviewCtx));
            assertEquals("approved",todos.page(1,10,true,reviewCtx).getRecords().get(0).getStatus());
            assertThrows(IllegalArgumentException.class,() ->
                    lifecycle.review(new CaseLifecycleRequest.Review(caseId,7L,"approve","重复提交"),reviewCtx));
            String nextStage=UUID.randomUUID().toString();
            jdbc.update("UPDATE case_record SET case_status='risk_review' WHERE id=? AND tenant_id=?",caseId,tenant);
            jdbc.update("INSERT INTO case_stage_instance(id,tenant_id,case_id,stage_code,attempt_no,stage_status,revision) "
                    + "VALUES(?,?,?,'intake',2,'pending',0)",nextStage,tenant,caseId);
            session.clearCache();
            assertEquals(nextStage,todos.page(1,10,false,reviewCtx).getRecords().get(0).getId());
            var rejected=lifecycle.review(new CaseLifecycleRequest.Review(caseId,8L,"reject","请补充材料"),reviewCtx);
            assertEquals(CaseRules.INTAKE_REJECTED,rejected.getCaseStatus());
            assertEquals("请补充材料",jdbc.queryForObject("SELECT opinion FROM case_opinion WHERE tenant_id=? AND case_id=? AND opinion_type='risk'",
                    String.class,tenant,caseId));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM case_opinion WHERE tenant_id=? AND case_id=? AND opinion_type='risk'",
                    Integer.class,tenant,caseId));
            assertEquals("rejected",jdbc.queryForObject("SELECT stage_status FROM case_stage_instance WHERE id=?",String.class,nextStage));
            String financeRole=UUID.randomUUID().toString();
            jdbc.update("INSERT INTO sys_role(id,tenant_id,role_code,role_name,delete_flag) VALUES(?,?,'finance-test','财务主管',0)",financeRole,tenant);
            jdbc.update("INSERT INTO sys_user_role(id,tenant_id,user_id,role_id,delete_flag) VALUES(UUID(),?,?,?,0)",tenant,reviewerId,financeRole);
            var withFinance=lifecycle.saveOpinion(new CaseLifecycleRequest.OpinionSave(caseId,9L,"finance","财务核对完成"),reviewCtx);
            assertEquals("财务核对完成",withFinance.getFinanceOpinion().getOpinion());
            assertEquals("风控测试主管",withFinance.getFinanceOpinion().getName());
        });
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_opinion WHERE tenant_id=? AND case_id=?",Integer.class,tenant,caseId));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_business_action WHERE tenant_id=? AND case_id=?",Integer.class,tenant,caseId));
    }

    @Test
    void shouldMoveReceiptFromSharedTodoToConfirmersDoneAndBookItOnce() {
        grant(CaseRules.EDIT);
        String caseId = UUID.randomUUID().toString();
        String reviewerId = UUID.randomUUID().toString();
        var reviewer = RequestContext.builder().tenantId(tenant).userId(reviewerId).username(reviewerId).build();
        var permission = new Permission();
        permission.setPerms(CaseRules.VIEW);
        when(users.getUserPermissionsInCurrentTenant(reviewerId)).thenReturn(List.of(permission));
        var reviewAccess = new CaseReviewAccessServiceImpl(jdbc);
        var todos = new CaseTodoServiceImpl(access, reviewAccess, session.getMapper(CaseTodoMapper.class));
        var notifications = mock(ICaseFinanceNotificationService.class);
        var finance = new CaseFinanceServiceImpl(access, reviewAccess, users, mock(ICaseInvoiceService.class),
                notifications, session.getMapper(CaseFinanceTransactionMapper.class),
                session.getMapper(CaseFinanceSummaryMapper.class), session.getMapper(CaseIntakeFeeMapper.class),
                session.getMapper(CaseIntakeClientMapper.class), session.getMapper(CaseInvoiceMapper.class),
                session.getMapper(CaseInvoiceAllocationMapper.class),
                session.getMapper(CaseBusinessActionMapper.class), records,
                session.getMapper(CaseUserRelationMapper.class));

        tx.executeWithoutResult(transaction -> {
            transaction.setRollbackOnly();
            insertRiskReviewer(reviewerId, tenant);
            var roleId = UUID.randomUUID().toString();
            jdbc.update("INSERT INTO sys_role(id,tenant_id,role_code,role_name,delete_flag) VALUES(?,?,'finance-test','财务主管',0)",
                    roleId, tenant);
            jdbc.update("INSERT INTO sys_user_role(id,tenant_id,user_id,role_id,delete_flag) VALUES(UUID(),?,?,?,0)",
                    tenant, reviewerId, roleId);
            jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_title,case_type,source_type,case_status,current_stage,revision,create_by) "
                    + "VALUES(?,?,?,'收款测试案件','civil','personal','closing','closing',4,?)", caseId, tenant, caseId.substring(0, 16), ctx.getUsername());
            jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,relation_type) VALUES(UUID(),?,?,?,'lead_lawyer')",
                    tenant, caseId, ctx.getUserId());
            jdbc.update("INSERT INTO case_intake_fee(id,tenant_id,case_id,fee_method,target_amount,cumulative_receivable) "
                    + "VALUES(UUID(),?,?,'one_time',100,100)", tenant, caseId);
            jdbc.update("INSERT INTO case_finance_transaction(id,tenant_id,case_id,transaction_type,transaction_status,counterparty_name,amount,applicant_user_id) "
                    + "VALUES(UUID(),?,?,'receipt','pending','其他租户',10,?)", UUID.randomUUID().toString(), caseId, ctx.getUserId());

            var submitted = finance.submitReceipt(new CaseFinanceRequest.SubmitReceipt(caseId, 4L,
                    CaseFinanceRules.RECEIPT, new BigDecimal("80.00"), CaseFinanceRules.LAWYER_FEE,
                    null, null, null, null, null, null, null, null, null, null, null, "receipt-test", null), ctx);
            assertTrue(submitted.getTransactions().isEmpty());
            assertEquals(0, submitted.getSummary().getCumulativeReceived().signum());
            String receiptId = submitted.getPendingReceipts().get(0).getId();
            assertEquals(0, todos.count(false, ctx));
            assertEquals(1, todos.count(false, reviewer));
            var task = todos.page(1, 1, false, reviewer).getRecords().get(0);
            assertEquals(receiptId, task.getId());
            assertEquals(CaseFinanceRules.TASK_STAGE, task.getStageCode());
            assertEquals(CaseFinanceRules.PENDING, task.getStatus());

            var confirmation = new CaseFinanceRequest.ConfirmReceipt(caseId, 5L, receiptId, "approve", null);
            var confirmed = finance.confirmReceipt(confirmation, reviewer);
            assertTrue(confirmed.getPendingReceipts().isEmpty());
            assertEquals(new BigDecimal("80.00"), confirmed.getSummary().getCumulativeReceived());
            assertEquals(1, confirmed.getTransactions().size());
            assertEquals(confirmed.getSummary().getCumulativeReceived(),
                    finance.confirmReceipt(confirmation, reviewer).getSummary().getCumulativeReceived());
            assertEquals(0, todos.count(false, reviewer));
            assertEquals(0, todos.count(true, ctx));
            var completed = todos.page(1, 1, true, reviewer);
            assertEquals(1, completed.getTotal());
            assertEquals(receiptId, completed.getRecords().get(0).getId());
            assertEquals(CaseFinanceRules.CONFIRMED, completed.getRecords().get(0).getStatus());
            String refundId = UUID.randomUUID().toString();
            String invoiceVoidId = UUID.randomUUID().toString();
            String invoiceRefundId = UUID.randomUUID().toString();
            jdbc.update("INSERT INTO case_finance_transaction(id,tenant_id,case_id,transaction_type,transaction_status,counterparty_name,amount,applicant_user_id) "
                            + "VALUES(?,?,?,'refund','pending','退款方',10,?),(?,?,?,'invoice_void','pending',NULL,10,?),(?,?,?,'invoice_refund','pending','退款方',10,?)",
                    refundId, tenant, caseId, ctx.getUserId(), invoiceVoidId, tenant, caseId, ctx.getUserId(),
                    invoiceRefundId, tenant, caseId, ctx.getUserId());
            session.clearCache();
            var adjustmentTasks = todos.page(1, 10, false, reviewer).getRecords();
            assertEquals(3, adjustmentTasks.size());
            assertEquals(Map.of(refundId, CaseFinanceRules.REFUND,
                            invoiceVoidId, CaseFinanceRules.INVOICE_VOID,
                            invoiceRefundId, CaseFinanceRules.INVOICE_REFUND),
                    adjustmentTasks.stream().collect(java.util.stream.Collectors.toMap(
                            entry -> entry.getId(), entry -> entry.getRequestType())));
            assertTrue(adjustmentTasks.stream().allMatch(entry -> CaseFinanceRules.TASK_STAGE.equals(entry.getStageCode())));
        });
        verify(notifications).send(any(), any(), same(ctx));
        verify(notifications).complete(any(), same(reviewer));
    }

    @Test
    void shouldGateApprovedFormalFileContentOnMatchingApplication() {
        grant(CaseRules.EDIT);
        String caseId = UUID.randomUUID().toString();
        String fileId = UUID.randomUUID().toString();
        String relationId = UUID.randomUUID().toString();
        String contractId = UUID.randomUUID().toString();
        var policy = new CaseContractContentPolicy(jdbc, access);
        tx.executeWithoutResult(transaction -> {
            transaction.setRollbackOnly();
            jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_title,case_type,source_type,case_status,current_stage,create_by) "
                    + "VALUES(?,?,?,'合同测试案件','civil','personal','closing','closing',?)", caseId, tenant, caseId.substring(0, 16), ctx.getUsername());
            jdbc.update("INSERT INTO sys_file_relation(id,tenant_id,file_id,biz_type,biz_id) VALUES(?,?,?,'case',?)",
                    relationId, tenant, fileId, caseId);
            jdbc.update("INSERT INTO case_contract(id,tenant_id,case_id,contract_name,contract_type,contract_status,contract_version,applicant_user_id,file_relation_id,applied_at) "
                    + "VALUES(?,?,?,'正式合同','formal','effective',1,?,?,NOW())", contractId, tenant, caseId, ctx.getUserId(), relationId);
            assertThrows(IllegalArgumentException.class, () -> policy.requireContentAccess(fileId, ctx));
            jdbc.update("INSERT INTO case_contract_application(id,tenant_id,case_id,contract_id,contract_type,template_name,copies,delivery_method,applicant_user_id,applied_at,application_status,revision) "
                    + "VALUES(UUID(),?,?,?,'formal','正式合同',1,'pickup','other',NOW(),'approved',0)", tenant, caseId, contractId);
            assertThrows(IllegalArgumentException.class, () -> policy.requireContentAccess(fileId, ctx));
            jdbc.update("UPDATE case_contract_application SET applicant_user_id=?,application_status='pending' WHERE contract_id=?", ctx.getUserId(), contractId);
            assertThrows(IllegalArgumentException.class, () -> policy.requireContentAccess(fileId, ctx));
            jdbc.update("UPDATE case_contract_application SET application_status='approved' WHERE contract_id=?", contractId);
            assertDoesNotThrow(() -> policy.requireContentAccess(fileId, ctx));
            jdbc.update("UPDATE case_contract_application SET application_status='rejected' WHERE contract_id=?", contractId);
            assertThrows(IllegalArgumentException.class, () -> policy.requireContentAccess(fileId, ctx));
        });
    }

    private void insertRiskReviewer(String userId,String tenantId) {
        String roleId=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO sys_user(id,username,realname,status,delete_flag) VALUES(?,?,'风控测试主管',1,0)",userId,userId);
        jdbc.update("INSERT INTO sys_role(id,tenant_id,role_code,role_name,delete_flag) VALUES(?,?,'fengkong','风控主管',0)",roleId,tenantId);
        jdbc.update("INSERT INTO sys_user_role(id,tenant_id,user_id,role_id,delete_flag) VALUES(UUID(),?,?,?,0)",tenantId,userId,roleId);
        jdbc.update("INSERT INTO sys_user_tenant(id,user_id,tenant_id,status,delete_flag) VALUES(UUID(),?,?,'1',0)",userId,tenantId);
    }

    @Test
    void shouldUploadContractsInOneReviewAndAdvanceOnlyAfterTheCurrentFormalFileIsApproved() {
        grant(CaseRules.EDIT);
        String caseId=UUID.randomUUID().toString();
        String reviewer=UUID.randomUUID().toString();
        var reviewCtx=RequestContext.builder().tenantId(tenant).userId(reviewer).username(reviewer).build();
        var permission=new Permission();permission.setPerms(CaseRules.VIEW);
        when(users.getUserPermissionsInCurrentTenant(reviewer)).thenReturn(List.of(permission));
        var minio=mock(MinioUtils.class);
        when(minio.uploadFileAndReturnObjectName(any(org.springframework.web.multipart.MultipartFile.class)))
                .thenAnswer(invocation -> "contract-test/"+UUID.randomUUID()+".pdf");
        var storage=new SysFilesServiceImpl(session.getMapper(SysFileRelationMapper.class),new SysFileMetadataServiceImpl(),minio,null);
        ReflectionTestUtils.setField(storage,"baseMapper",session.getMapper(SysFilesMapper.class));
        var notifications=mock(ICaseRiskNotificationService.class);
        var service=new CaseContractServiceImpl(access,new CaseReviewAccessServiceImpl(jdbc),storage,notifications,records,
                session.getMapper(CaseContractMapper.class),session.getMapper(CaseStageInstanceMapper.class),
                session.getMapper(CaseBusinessActionMapper.class),users,new CaseNumberServiceImpl(session.getMapper(CaseNumberSequenceMapper.class)));
        var todos=new CaseTodoServiceImpl(access,new CaseReviewAccessServiceImpl(jdbc),session.getMapper(CaseTodoMapper.class));
        tx.executeWithoutResult(transaction -> {
            transaction.setRollbackOnly();insertRiskReviewer(reviewer,tenant);
            jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_title,case_type,source_type,case_status,current_stage,revision,create_by) "
                    + "VALUES(?,?,?,'合同测试案件','civil','personal','intake_approved','contract',7,'tester')",caseId,tenant,caseId.substring(0,16));
            jdbc.update("UPDATE case_record SET case_serial_no='N2611001' WHERE tenant_id=? AND id=?",tenant,caseId);
            jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,relation_type) VALUES(UUID(),?,?,'tester','lead_lawyer')",tenant,caseId);
            jdbc.update("INSERT INTO case_stage_instance(id,tenant_id,case_id,stage_code,attempt_no,stage_status,reviewer_user_id,revision) "
                    + "VALUES(UUID(),?,?,'intake',1,'approved',?,0)",tenant,caseId,reviewer);
            var file=new MockMultipartFile("file","合同预审.pdf","application/pdf",new byte[]{1,2,3});
            var first=service.upload(contractUpload(caseId,7L,"preliminary"),file,ctx);
            assertEquals(1,first.getPreliminaryContracts().size());assertFalse(first.isCanApprove());assertTrue(first.isCanSubmit());
            String originalContract=first.getPreliminaryContracts().get(0).getId();
            String originalRelation=jdbc.queryForObject("SELECT file_relation_id FROM case_contract WHERE id=?",String.class,originalContract);
            assertEquals("intake_approved",records.selectById(caseId).getCaseStatus());
            assertEquals(0,todos.count(false,reviewCtx));
            verifyNoInteractions(notifications);
            var appended=service.upload(contractUpload(caseId,8L,"preliminary"),file,ctx);
            assertEquals(1,appended.getPreliminaryContracts().size());assertTrue(appended.isCanSubmit());
            assertNotEquals(originalContract,appended.getPreliminaryContracts().get(0).getId());
            assertEquals(1,jdbc.queryForObject("SELECT delete_flag FROM case_contract WHERE id=?",Integer.class,originalContract));
            assertEquals(1,jdbc.queryForObject("SELECT delete_flag FROM sys_file_relation WHERE id=?",Integer.class,originalRelation));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_stage_instance WHERE tenant_id=? AND case_id=? AND stage_code='contract'",
                    Integer.class,tenant,caseId));
            var submitted=service.submit(new CaseContractRequest.Submit(caseId,9L),ctx);
            assertFalse(submitted.isCanUploadPreliminary());assertFalse(submitted.isCanSubmit());
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM case_stage_instance WHERE tenant_id=? AND case_id=? AND stage_code='contract' AND stage_status='pending'",
                    Integer.class,tenant,caseId));
            assertEquals(1,todos.count(false,reviewCtx));
            assertEquals("contract",todos.page(1,10,false,reviewCtx).getRecords().get(0).getStageCode());
            assertEquals(1,todos.count(true,reviewCtx));
            assertThrows(IllegalArgumentException.class,() -> service.submit(new CaseContractRequest.Submit(caseId,10L),ctx));
            assertThrows(IllegalArgumentException.class,() -> service.upload(contractUpload(caseId,10L,"preliminary"),file,ctx));
            assertThrows(IllegalArgumentException.class,() -> service.approve(new CaseContractRequest.Approve(caseId,10L,null),reviewCtx));
            assertThrows(IllegalArgumentException.class,() -> service.upload(contractUpload(caseId,10L,"formal"),file,ctx));
            var formal=service.upload(contractUpload(caseId,10L,"formal"),new MockMultipartFile("file","盖章合同.pdf","application/pdf",new byte[]{4,5,6}),reviewCtx);
            assertTrue(formal.isCanApprove());assertEquals(1,formal.getFormalContracts().size());
            assertNotNull(formal.getFormalContracts().get(0).getFileId());
            var completed=service.approve(new CaseContractRequest.Approve(caseId,11L,"盖章确认"),reviewCtx);
            assertFalse(completed.isCanApprove());assertEquals(12L,completed.getRevision());
            assertEquals("contract_effective",records.selectById(caseId).getCaseStatus());
            assertEquals("closing",records.selectById(caseId).getCurrentStage());
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM case_contract WHERE tenant_id=? AND case_id=? AND contract_status='effective'",
                    Integer.class,tenant,caseId));
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_relation WHERE tenant_id=? AND biz_type='case' AND biz_id=? AND biz_purpose='contract' AND delete_flag=0",
                    Integer.class,tenant,caseId));
            assertEquals(0,todos.count(false,reviewCtx));assertEquals(2,todos.count(true,reviewCtx));
            assertEquals(2,todos.page(1,1,true,reviewCtx).getTotal());
            assertEquals("contract",todos.page(1,1,true,reviewCtx).getRecords().get(0).getStageCode());
            assertEquals("intake",todos.page(2,1,true,reviewCtx).getRecords().get(0).getStageCode());
            assertThrows(IllegalArgumentException.class,() -> service.approve(new CaseContractRequest.Approve(caseId,10L,null),reviewCtx));
            verify(notifications,times(1)).sendContract(any(),any(),eq(ctx));
            // 下一轮重传只能替换本轮草稿，上一轮提交的预审和正式文件仍然有效。
            jdbc.update("UPDATE case_record SET case_status='contract_rejected',current_stage='contract' WHERE tenant_id=? AND id=?",tenant,caseId);
            session.clearCache();
            service.upload(contractUpload(caseId,12L,"preliminary"),file,ctx);
            var newDraft=service.upload(contractUpload(caseId,13L,"preliminary"),file,ctx);
            assertEquals(2,newDraft.getPreliminaryContracts().size());assertEquals(1,newDraft.getFormalContracts().size());
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM case_contract WHERE tenant_id=? AND case_id=? AND contract_status='effective' AND delete_flag=0",Integer.class,tenant,caseId));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM case_stage_instance WHERE tenant_id=? AND case_id=? AND stage_code='contract'",Integer.class,tenant,caseId));
            verify(notifications,times(1)).sendContract(any(),any(),eq(ctx));
        });
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_contract WHERE tenant_id=? AND case_id=?",Integer.class,tenant,caseId));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_relation WHERE tenant_id=? AND biz_id=?",Integer.class,tenant,caseId));
    }

    private CaseContractRequest.Upload contractUpload(String caseId,long revision,String type) {
        var request=new CaseContractRequest.Upload();request.setCaseId(caseId);request.setRevision(revision);request.setContractType(type);return request;
    }

    @Test
    void shouldReplaceLegacyFormalDuplicatesAndResubmitRejectedContractsWithoutLosingHistory() {
        grant(CaseRules.EDIT);String caseId=UUID.randomUUID().toString();String reviewer=UUID.randomUUID().toString();
        var reviewCtx=RequestContext.builder().tenantId(tenant).userId(reviewer).username(reviewer).build();
        var view=new Permission();view.setPerms(CaseRules.VIEW);
        when(users.getUserPermissionsInCurrentTenant(reviewer)).thenReturn(List.of(view));
        var minio=mock(MinioUtils.class);
        when(minio.uploadFileAndReturnObjectName(any(org.springframework.web.multipart.MultipartFile.class)))
                .thenAnswer(invocation -> "contract-test/"+UUID.randomUUID()+".pdf");
        var storage=new SysFilesServiceImpl(session.getMapper(SysFileRelationMapper.class),new SysFileMetadataServiceImpl(),minio,null);
        ReflectionTestUtils.setField(storage,"baseMapper",session.getMapper(SysFilesMapper.class));
        var notifications=mock(ICaseRiskNotificationService.class);var reviewAccess=new CaseReviewAccessServiceImpl(jdbc);
        var service=new CaseContractServiceImpl(access,reviewAccess,storage,notifications,records,
                session.getMapper(CaseContractMapper.class),session.getMapper(CaseStageInstanceMapper.class),
                session.getMapper(CaseBusinessActionMapper.class),users,new CaseNumberServiceImpl(session.getMapper(CaseNumberSequenceMapper.class)));
        var todos=new CaseTodoServiceImpl(access,reviewAccess,session.getMapper(CaseTodoMapper.class));
        tx.executeWithoutResult(transaction -> {
            transaction.setRollbackOnly();insertRiskReviewer(reviewer,tenant);
            jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_title,case_type,source_type,case_status,current_stage,revision,create_by) "
                    + "VALUES(?,?,?,'退回重传合同案件','civil','personal','intake_approved','contract',7,'tester')",caseId,tenant,caseId.substring(0,16));
            jdbc.update("UPDATE case_record SET case_serial_no='N2611001' WHERE tenant_id=? AND id=?",tenant,caseId);
            jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,relation_type) VALUES(UUID(),?,?,'tester','lead_lawyer')",tenant,caseId);
            var file=new MockMultipartFile("file","合同.pdf","application/pdf",new byte[]{1,2,3});
            service.upload(contractUpload(caseId,7L,"preliminary"),file,ctx);
            service.submit(new CaseContractRequest.Submit(caseId,8L),ctx);
            var firstFormal=service.upload(contractUpload(caseId,9L,"formal"),file,reviewCtx).getFormalContracts().get(0);
            String historicalRelation=jdbc.queryForObject("SELECT file_relation_id FROM case_contract WHERE id=?",String.class,firstFormal.getId());
            var rejected=service.reject(new CaseContractRequest.Reject(caseId,10L,"  请修改盖章条款  "),reviewCtx);
            assertFalse(rejected.isCanReject());assertFalse(rejected.isCanApprove());
            assertEquals("contract_rejected",records.selectById(caseId).getCaseStatus());
            assertEquals(0,todos.count(false,reviewCtx));assertEquals(1,todos.count(true,reviewCtx));
            assertEquals("rejected",todos.page(1,10,true,reviewCtx).getRecords().get(0).getStatus());
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM case_contract WHERE tenant_id=? AND case_id=? AND contract_status='rejected' AND review_user_id=? AND review_comment='请修改盖章条款' AND reviewed_at IS NOT NULL AND required_flag=0 AND delete_flag=0",
                    Integer.class,tenant,caseId,reviewer));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM case_business_action WHERE tenant_id=? AND case_id=? AND action_code='contract_reject' AND action_status='rejected' AND remark='请修改盖章条款'",
                    Integer.class,tenant,caseId));
            assertThrows(IllegalArgumentException.class,() -> service.reject(new CaseContractRequest.Reject(caseId,11L,"重复退回"),reviewCtx));
            assertThrows(IllegalArgumentException.class,() -> service.submit(new CaseContractRequest.Submit(caseId,11L),ctx));
            service.upload(contractUpload(caseId,11L,"preliminary"),file,ctx);
            service.submit(new CaseContractRequest.Submit(caseId,12L),ctx);
            // 上一轮已有正式文件不能让新轮次直接通过。
            assertThrows(IllegalArgumentException.class,() -> service.approve(new CaseContractRequest.Approve(caseId,13L,null),reviewCtx));
            assertTrue(service.detail(caseId,reviewCtx).isCanReject());
            var currentFormal=service.upload(contractUpload(caseId,13L,"formal"),file,reviewCtx).getFormalContracts().get(0);
            String currentRelation=jdbc.queryForObject("SELECT file_relation_id FROM case_contract WHERE id=?",String.class,currentFormal.getId());
            String stageId=jdbc.queryForObject("SELECT id FROM case_stage_instance WHERE tenant_id=? AND case_id=? AND stage_code='contract' AND attempt_no=2",String.class,tenant,caseId);
            // 模拟旧版同一轮次追加过多份正式合同；查询仅展示最新，重传清理全部旧记录。
            var upload=new com.lawoffice.system.req.FileUploadReq();upload.setBizType("case");upload.setBizId(caseId);upload.setBizPurpose("contract");
            var duplicateFile=storage.uploadFile(reviewer,file,upload);String duplicate=UUID.randomUUID().toString();
            jdbc.update("INSERT INTO case_contract(id,tenant_id,case_id,contract_name,contract_type,contract_status,contract_version,applicant_user_id,file_relation_id,required_flag,applied_at,delete_flag) "
                    + "VALUES(?,?,?,'旧版重复正式合同','formal','pending',2,?,?,1,?,0)",duplicate,tenant,caseId,reviewer,duplicateFile.getRelationId(),currentFormal.getAppliedAt().plusSeconds(1));
            jdbc.update("INSERT INTO case_business_action(id,tenant_id,case_id,stage_instance_id,stage_code,action_code,action_status,related_type,related_id,operator_user_id,operated_at,delete_flag) "
                    + "VALUES(UUID(),?,?,?,'contract','contract_upload_formal','submitted','contract',?,?,NOW(),0)",tenant,caseId,stageId,duplicate,reviewer);
            session.clearCache();
            var legacy=service.detail(caseId,reviewCtx);
            assertEquals(2,legacy.getFormalContracts().size());
            assertEquals(duplicate,legacy.getFormalContracts().stream().filter(contract -> contract.getContractVersion()==2).findFirst().orElseThrow().getId());
            var replaced=service.upload(contractUpload(caseId,14L,"formal"),file,reviewCtx);
            assertEquals(2,replaced.getFormalContracts().size());assertTrue(replaced.isCanApprove());
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM case_contract WHERE tenant_id=? AND case_id=? AND contract_type='formal' AND contract_version=2 AND delete_flag=0",Integer.class,tenant,caseId));
            for (String id:List.of(currentFormal.getId(),duplicate)) {
                assertEquals(1,jdbc.queryForObject("SELECT delete_flag FROM case_contract WHERE id=?",Integer.class,id));
            }
            for (String relation:List.of(currentRelation,duplicateFile.getRelationId())) {
                assertEquals(1,jdbc.queryForObject("SELECT delete_flag FROM sys_file_relation WHERE id=?",Integer.class,relation));
                assertEquals(0,jdbc.queryForObject("SELECT f.delete_flag FROM sys_files f JOIN sys_file_relation r ON r.file_id=f.id WHERE r.id=?",Integer.class,relation));
            }
            assertEquals(0,jdbc.queryForObject("SELECT delete_flag FROM case_contract WHERE id=?",Integer.class,firstFormal.getId()));
            assertEquals(0,jdbc.queryForObject("SELECT delete_flag FROM sys_file_relation WHERE id=?",Integer.class,historicalRelation));
            var completed=service.approve(new CaseContractRequest.Approve(caseId,15L,"已修正"),reviewCtx);
            assertEquals(16L,completed.getRevision());assertFalse(completed.isCanReject());
            assertEquals(0,todos.count(false,reviewCtx));assertEquals(2,todos.count(true,reviewCtx));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_contract WHERE tenant_id=? AND case_id=? AND required_flag=1 AND delete_flag=0 AND contract_status NOT IN ('effective','terminated')",Integer.class,tenant,caseId));
            var lifecycle=new CaseLifecycleServiceImpl(access,intake,records,session.getMapper(CaseStageInstanceMapper.class),
                    session.getMapper(CaseBusinessActionMapper.class),session.getMapper(CaseContractMapper.class),jdbc,
                    session.getMapper(CaseOpinionMapper.class),reviewAccess,notifications,mock(ICaseFileService.class));
            var closing=lifecycle.action(new CaseLifecycleRequest.Action(caseId,16L,CaseRules.ACTION_CLOSURE_SUBMIT,"after-contract-rejection",null,null,null),ctx);
            assertEquals(CaseRules.CLOSE_RISK_PENDING,closing.getCaseStatus());
            verify(notifications,times(2)).sendContract(any(),any(),eq(ctx));
            verify(notifications,times(2)).complete(any(),eq(reviewCtx));verify(minio,never()).deleteFile(anyString());
        });
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_contract WHERE tenant_id=? AND case_id=?",Integer.class,tenant,caseId));
    }

    @Test
    void shouldRollbackTheNewContractReviewWhenNoActiveRiskRecipientExists() {
        grant(CaseRules.EDIT);String caseId=UUID.randomUUID().toString();
        var storage=mock(com.lawoffice.system.service.ISysFilesService.class);
        var storedFile=new com.lawoffice.system.vo.FileUploadVO();storedFile.setRelationId("draft-relation");
        when(storage.listFilesByBiz("case",caseId)).thenReturn(List.of(storedFile));
        var reviewAccess=new CaseReviewAccessServiceImpl(jdbc);
        var notifications=new CaseRiskNotificationServiceImpl(reviewAccess,mock(com.lawoffice.message.service.IMessageService.class),
                mock(com.lawoffice.message.mapper.SysMessageActionMapper.class),new ObjectMapper());
        var service=new CaseContractServiceImpl(access,reviewAccess,storage,notifications,records,session.getMapper(CaseContractMapper.class),
                session.getMapper(CaseStageInstanceMapper.class),session.getMapper(CaseBusinessActionMapper.class),users,new CaseNumberServiceImpl(session.getMapper(CaseNumberSequenceMapper.class)));

        assertThrows(IllegalArgumentException.class,() -> tx.executeWithoutResult(transaction -> {
            jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_title,case_type,source_type,case_status,current_stage,revision,create_by) "
                    + "VALUES(?,?,?,'无审核人案件','civil','personal','intake_approved','contract',7,'tester')",caseId,tenant,caseId.substring(0,16));
            jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,relation_type) VALUES(UUID(),?,?,'tester','lead_lawyer')",tenant,caseId);
            jdbc.update("INSERT INTO case_contract(id,tenant_id,case_id,contract_name,contract_type,contract_status,contract_version,applicant_user_id,file_relation_id,required_flag,delete_flag) "
                    + "VALUES(UUID(),?,?,'待提交合同','preliminary','draft',1,'tester','draft-relation',1,0)",tenant,caseId);
            var error=assertThrows(IllegalArgumentException.class,() -> service.submit(new CaseContractRequest.Submit(caseId,7L),ctx));
            assertTrue(error.getMessage().contains("风控主管"));throw error;
        }));

        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_stage_instance WHERE tenant_id=? AND case_id=?",Integer.class,tenant,caseId));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM case_contract WHERE tenant_id=? AND case_id=?",Integer.class,tenant,caseId));
        verify(storage,never()).uploadFile(anyString(),any(),any());
    }

}
