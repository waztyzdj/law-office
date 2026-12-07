package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.impl.CaseAccessServiceImpl;
import com.lawoffice.casefile.service.impl.CasePageServiceImpl;
import com.lawoffice.casefile.vo.CasePageVO;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.service.IUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 在真实 MySQL 上运行完整列表查询，所有测试数据使用独立租户并在事务内回滚。 */
class CasePagePersistenceIT {
    private final String tenant=UUID.randomUUID().toString();
    private final RequestContext context=RequestContext.builder().tenantId(tenant).userId("viewer").username("viewer").build();
    private JdbcTemplate jdbc;
    private DataSourceTransactionManager manager;
    private TransactionStatus transaction;
    private CasePageServiceImpl service;
    private String a,b,c;

    @BeforeEach
    void setUp() throws Exception {
        String url=System.getenv("CASE_TEST_JDBC_URL");assertNotNull(url,"请配置完整案件测试库");
        var ds=new DriverManagerDataSource(url,System.getenv("CASE_TEST_DB_USER"),System.getenv("CASE_TEST_DB_PASSWORD"));
        jdbc=new JdbcTemplate(ds);manager=new DataSourceTransactionManager(ds);
        transaction=manager.getTransaction(new DefaultTransactionDefinition());
        var config=new MybatisConfiguration();config.setLocalCacheScope(org.apache.ibatis.session.LocalCacheScope.STATEMENT);config.addMapper(CaseRecordMapper.class);
        var plugin=new MybatisPlusInterceptor();plugin.addInnerInterceptor(new PaginationInnerInterceptor());
        var factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);factory.setPlugins(plugin);
        var mapper=new SqlSessionTemplate(factory.getObject()).getMapper(CaseRecordMapper.class);
        var users=mock(IUserService.class);var permission=new Permission();permission.setPerms("case:view");
        when(users.getUserPermissionsInCurrentTenant("viewer")).thenReturn(List.of(permission));
        var access=new CaseAccessServiceImpl(mapper,users,jdbc,mock(ICaseReviewAccessService.class));
        service=new CasePageServiceImpl(mapper,access,jdbc);TenantContextHolder.setCurrentTenantId(tenant);
        jdbc.update("INSERT INTO sys_tenant(id,name) VALUES(?,'测试分所')",tenant);
        a=seed("a","civil","public","contract_effective","viewer","文字%_!\\");
        b=seed("b","criminal","personal","draft","viewer","文字abc");
        c=seed("c","civil","personal","canceled","viewer","空信息");
        seed("hidden","civil","public","draft","someone-else","文字%_!\\");
        jdbc.update("UPDATE case_record SET bid_status='won',internal_project=1 WHERE id=?",a);
        jdbc.update("UPDATE case_record SET bid_status='bidding',internal_project=0 WHERE id=?",b);
        intake(a,true,"文字%_!\\","2026-12-05 23:59:59");intake(b,false,"文字abc","2026-12-06 00:00:00");
        fee(a,"risk_agency",100);fee(b,"semi_risk_agency",2);
        for(String role:List.of("entrusting","relative_opponent","interested_party","criminal_suspect")) {party(a,role,"主体%_!\\",false);party(b,role,"主体abc",false);}
        member(a,"lead_lawyer","exact-user");member(b,"lead_lawyer","exact-user-extra");
        member(a,"co_lawyer","co-user");member(a,"legal_assistant","assistant-user");
        stage(a,"intake",1,"approved","2026-12-04 00:00:00","2026-12-04 00:00:00");
        stage(a,"intake",2,"approved","2026-12-05 00:00:00","2026-12-05 23:59:59");
        stage(b,"intake",1,"approved","2026-12-05 00:00:00","2026-12-05 23:59:59");stage(b,"intake",2,"pending","2026-12-06 00:00:00",null);
        stage(a,"closing",1,"approved","2026-12-05 00:00:00","2026-12-05 23:59:59");
        stage(b,"closing",1,"approved","2026-12-05 00:00:00","2026-12-05 23:59:59");stage(b,"closing",2,"pending","2026-12-06 00:00:00",null);
        contract(a,"terminated","2026-12-05 23:59:59",false);contract(b,"effective","2026-12-06 00:00:00",false);
    }

    @AfterEach
    void clean() { if(transaction!=null)manager.rollback(transaction);TenantContextHolder.clear(); }

    @Test
    void shouldMatchEveryLiteralTextFieldWithoutTreatingPercentUnderscoreOrBackslashAsWildcards() {
        for (Consumer<CaseRequest.Page> filter:List.<Consumer<CaseRequest.Page>>of(
                p -> p.setCaseSerialNo("N26%_!\\"),p -> p.setCaseNo("编号%_!\\"),p -> p.setCaseTitle("%_!\\"),
                p -> p.setKeyword("%_!\\"),p -> p.setEntrustingName("%_!\\"),p -> p.setOpponentName("%_!\\"),
                p -> p.setInterestedPartyName("%_!\\"),p -> p.setCriminalSuspectName("%_!\\"),
                p -> p.setCaseDescription("%_!\\"),p -> p.setOverseasCountries("%_!\\"))) {
            assertEquals(List.of(a),ids(query(filter)));
        }
        assertEquals(0,query(p -> p.setCaseTitle("' OR 1=1 --")).getTotal());
    }

    @Test
    void shouldApplyMultiSelectOrAndCrossFieldAndWithExactRoleIdsAndNullableFlags() {
        assertEquals(3,query(p -> {p.setSourceTypes(List.of("public","personal"));p.setCaseStatuses(List.of("draft","contract_effective","canceled"));}).getTotal());
        for(Consumer<CaseRequest.Page> filter:List.<Consumer<CaseRequest.Page>>of(
                p -> p.setLeadLawyerIds(List.of("exact-user")),p -> p.setCoLawyerIds(List.of("co-user")),
                p -> p.setLegalAssistantIds(List.of("assistant-user")),p -> p.setBidStatus("won"),
                p -> p.setLegalAid(true),p -> p.setInternalProject(true),p -> p.setFeeMethod("risk_agency"),
                p -> p.setSourceTypes(List.of("public")),p -> p.setCaseStatuses(List.of("contract_effective"))))
            assertEquals(List.of(a),ids(query(filter)));
        for(Consumer<CaseRequest.Page> filter:List.<Consumer<CaseRequest.Page>>of(
                p -> p.setLeadLawyerIds(List.of("exact-user-extra")),p -> p.setLegalAid(false),p -> p.setInternalProject(false),
                p -> p.setFeeMethod("semi_risk_agency"),p -> p.setBidStatus("bidding")))
            assertEquals(List.of(b),ids(query(filter)));
        assertEquals(List.of(a),ids(query(p -> {p.setLeadLawyerIds(List.of("exact-user"));p.setCoLawyerIds(List.of("co-user"));p.setLegalAssistantIds(List.of("assistant-user"));p.setBidStatus("won");p.setLegalAid(true);p.setInternalProject(true);p.setFeeMethod("risk_agency");})));
        assertEquals(List.of(b),ids(query(p -> {p.setLegalAid(false);p.setInternalProject(false);p.setFeeMethod("semi_risk_agency");p.setBidStatus("bidding");})));
        assertEquals(0,query(p -> p.setLeadLawyerIds(List.of("co-user"))).getTotal());
        assertEquals(0,query(p -> p.setCoLawyerIds(List.of("exact-user"))).getTotal());
        assertEquals(0,query(p -> p.setLegalAssistantIds(List.of("co-user"))).getTotal());
        assertEquals(0,query(p -> {p.setBidStatus("won");p.setSourceTypes(List.of("personal"));}).getTotal());
        assertEquals(0,query(p -> p.setBidStatus("lost")).getTotal());
        assertEquals(1,query(p -> p.setInternalProject(false)).getTotal());
    }

    @Test
    void shouldUseInclusiveEndDatesAndLatestStageAttemptsForAllFiveDateFields() {
        LocalDate day=LocalDate.of(2026,12,5);
        for(Consumer<CaseRequest.Page> filter:List.<Consumer<CaseRequest.Page>>of(
                p -> {p.setReceivedFrom(day);p.setReceivedTo(day);},p -> {p.setReviewedFrom(day);p.setReviewedTo(day);},
                p -> {p.setClosureAppliedFrom(day);p.setClosureAppliedTo(day);},p -> {p.setClosureApprovedFrom(day);p.setClosureApprovedTo(day);},
                p -> {p.setContractEffectiveFrom(day);p.setContractEffectiveTo(day);})) assertEquals(List.of(a),ids(query(filter)));
        assertEquals(List.of(a),ids(query(p -> p.setReceivedTo(day))));
        assertEquals(List.of(b),ids(query(p -> p.setReceivedFrom(day.plusDays(1)))));
        assertThrows(IllegalArgumentException.class,() -> query(p -> {p.setReceivedFrom(day.plusDays(1));p.setReceivedTo(day);}));
        assertEquals(0,query(p -> {p.setReviewedFrom(day.minusDays(1));p.setReviewedTo(day.minusDays(1));}).getTotal());
        contract(c,"pending","2026-12-05 12:00:00",false);contract(c,"effective","2026-12-05 12:00:00",true);
        assertEquals(List.of(a),ids(query(p -> {p.setContractEffectiveFrom(day);p.setContractEffectiveTo(day);})));
    }

    @Test
    void shouldIntersectTenantVisibilityScopeAndLogicalDeletionWithoutLeakingDeletedParties() {
        String foreign=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_type,case_title,source_type,case_status,create_by) VALUES(?,?,'foreign','civil','文字%_!','public','draft','viewer')",foreign,tenant+"other");
        String removed=seed("removed","civil","public","draft","viewer","已删除");jdbc.update("UPDATE case_record SET delete_flag=1 WHERE id=?",removed);
        party(c,"entrusting","已删除主体",true);
        assertEquals(3,query(p -> {}).getTotal());
        assertEquals(List.of(a),ids(query(p -> p.setScope("public"))));
        assertEquals(List.of(c),ids(query(p -> p.setScope("history"))));
        assertEquals(0,query(p -> p.setEntrustingName("已删除主体")).getTotal());
        assertNull(query(p -> p.setCaseTitle("空信息")).getRecords().get(0).getEntrustingNames());
        member(b,"lead_lawyer","viewer");assertEquals(List.of(b),ids(query(p -> p.setScope("lead_lawyer"))));
        jdbc.update("UPDATE case_user_relation SET delete_flag=1 WHERE tenant_id=? AND case_id=? AND user_id='viewer'",tenant,b);
        assertEquals(0,query(p -> p.setScope("lead_lawyer")).getTotal());
    }

    @Test
    void shouldSortNumericMoneyFromFinanceSummaryAndUseFeeFallbackOnlyWhenSummaryIsMissing() {
        summary(a,10,2);summary(b,2,10);
        jdbc.update("INSERT INTO case_finance_transaction(id,tenant_id,case_id,transaction_type,transaction_status,counterparty_name,amount,applicant_user_id) VALUES(UUID(),?,?,'receipt','pending','付款人',9999,'viewer'),(UUID(),?,?,'refund','confirmed','退款人',9999,'viewer')",tenant,a,tenant,b);
        assertEquals(List.of(b,a,c),ids(query(p -> {p.setSortBy("received");p.setAscending(false);} )));
        assertEquals(List.of(a,b,c),ids(query(p -> {p.setSortBy("receivable");p.setAscending(false);} )));
        jdbc.update("DELETE FROM case_finance_summary WHERE tenant_id=? AND case_id=?",tenant,a);
        jdbc.update("INSERT INTO case_finance_transaction(id,tenant_id,case_id,transaction_type,transaction_status,counterparty_name,amount,applicant_user_id) VALUES(UUID(),?,?,'receipt','confirmed','付款人',8888,'viewer')",tenant,a);
        var result=query(p -> {p.setSortBy("receivable");p.setAscending(false);});
        assertEquals(a,result.getRecords().get(0).getId());assertEquals("100.00",result.getRecords().get(0).getCumulativeReceivable().toPlainString());
        assertEquals("0",result.getRecords().stream().filter(row -> row.getId().equals(a)).findFirst().orElseThrow().getCumulativeReceived().stripTrailingZeros().toPlainString());
    }

    @Test
    void shouldKeepCountsBeforeTypeFilterPaginationStableAndBatchListSummariesSafe() {
        var first=query(p -> {p.setCaseType("civil");p.setPageSize(1);p.setAscending(true);});
        var second=query(p -> {p.setCaseType("civil");p.setPageSize(1);p.setPageNum(2);p.setAscending(true);});
        assertEquals(Map.of("civil",2L,"criminal",1L),first.getTypeCounts());assertEquals(2,first.getTotal());
        assertNotEquals(first.getRecords().get(0).getId(),second.getRecords().get(0).getId());
        var row=query(p -> p.setCaseNo("编号%_!\\")).getRecords().get(0);
        assertEquals("测试分所",row.getTenantName());assertEquals("主体%_!\\",row.getOpponentNames());
        assertEquals("文字%_!\\",row.getCaseDescription());assertEquals(4,row.getStages().size());
        assertEquals(2,row.getStages().get(0).getAttemptNo());assertEquals("approved",row.getStages().get(0).getStageStatus());
        var canceled=query(p -> p.setCaseTitle("空信息")).getRecords().get(0);
        assertTrue(canceled.getStages().stream().noneMatch(stage -> "approved".equals(stage.getStageStatus())));
        assertFalse(new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().valueToTree(row).has("idNo"));
    }

    private CasePageVO query(Consumer<CaseRequest.Page> filter) {var request=new CaseRequest.Page(1,100,null,null,null,"all",null,"created",false);filter.accept(request);return service.page(request,context);}
    private List<String> ids(CasePageVO result) {return result.getRecords().stream().map(row -> row.getId()).toList();}
    private String seed(String suffix,String type,String source,String status,String creator,String title) {
        String id=tenant+suffix;String number="a".equals(suffix)?"编号%_!\\":suffix;
        jdbc.update("INSERT INTO case_record(id,tenant_id,case_no,case_serial_no,case_type,case_title,source_type,case_status,current_stage,create_by,create_time) VALUES(?,?,?,?,?,?,?,?,'intake',?,'2026-12-01 00:00:00')",id,tenant,number,"a".equals(suffix)?"N26%_!\\":null,type,title,source,status,creator);return id;
    }
    private void intake(String id,boolean aid,String text,String created) {
        jdbc.update("INSERT INTO case_intake_info(id,tenant_id,case_id,litigation_stages_json,legal_aid,overseas_legal_service,overseas_countries,court_name,case_description,create_time) VALUES(UUID(),?,?,JSON_ARRAY('first_instance'),?,1,?,'法院',?,?)",tenant,id,aid,text,text,created);
    }
    private void fee(String id,String method,int amount) {jdbc.update("INSERT INTO case_intake_fee(id,tenant_id,case_id,fee_method,target_amount,cumulative_receivable) VALUES(UUID(),?,?,?,0,?)",tenant,id,method,amount);}
    private void member(String id,String role,String user) {jdbc.update("INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,user_name_snapshot,relation_type) VALUES(UUID(),?,?,?,'办理人',?)",tenant,id,user,role);}
    private void party(String id,String role,String name,boolean deleted) {
        String party=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO case_party(id,tenant_id,case_id,party_type,party_name,delete_flag) VALUES(?,?,?,'person',?,?)",party,tenant,id,name,deleted?1:0);
        jdbc.update("INSERT INTO case_party_relation(id,tenant_id,case_id,party_id,relation_type,relation_name_snapshot,sort_order) VALUES(UUID(),?,?,?,?,?,0)",tenant,id,party,role,name);
    }
    private void stage(String id,String code,int attempt,String status,String submitted,String reviewed) {jdbc.update("INSERT INTO case_stage_instance(id,tenant_id,case_id,stage_code,attempt_no,stage_status,submitted_at,reviewed_at) VALUES(UUID(),?,?,?,?,?,?,?)",tenant,id,code,attempt,status,submitted,reviewed);}
    private void summary(String id,int receivable,int received) {jdbc.update("INSERT INTO case_finance_summary(id,tenant_id,case_id,cumulative_receivable,cumulative_received) VALUES(UUID(),?,?,?,?)",tenant,id,receivable,received);}
    private void contract(String id,String status,String effective,boolean removed) {
        String file=UUID.randomUUID().toString(),relation=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO sys_files(id,tenant_id,file_name,delete_flag) VALUES(?,?,'合同',?)",file,tenant,removed?1:0);
        jdbc.update("INSERT INTO sys_file_relation(id,tenant_id,file_id,biz_type,biz_id,relation_type,delete_flag) VALUES(?,?,?,'case',?,1,0)",relation,tenant,file,id);
        jdbc.update("INSERT INTO case_contract(id,tenant_id,case_id,contract_name,contract_type,contract_status,effective_at,file_relation_id,applicant_user_id) VALUES(UUID(),?,?,'合同','formal',?,?,?,'viewer')",tenant,id,status,effective,relation);
    }
}
