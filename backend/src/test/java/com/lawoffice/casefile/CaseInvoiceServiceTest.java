package com.lawoffice.casefile;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.entity.CaseBusinessAction;
import com.lawoffice.casefile.entity.CaseInvoice;
import com.lawoffice.casefile.entity.CaseInvoiceAllocation;
import com.lawoffice.casefile.entity.CaseContract;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseBusinessActionMapper;
import com.lawoffice.casefile.mapper.CaseContractMapper;
import com.lawoffice.casefile.mapper.CaseInvoiceAllocationMapper;
import com.lawoffice.casefile.mapper.CaseInvoiceMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.req.CaseInvoiceRequest;
import com.lawoffice.casefile.vo.CaseInvoiceVO;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseApplicationNotificationService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.ICaseInvoiceReceiptService;
import com.lawoffice.system.service.ISysConfigService;
import com.lawoffice.casefile.service.ICaseNumberService;
import com.lawoffice.casefile.service.ICaseUserAddressService;
import com.lawoffice.casefile.service.impl.CaseInvoiceServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.vo.FileUploadVO;
import org.springframework.mock.web.MockMultipartFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.mockito.ArgumentCaptor;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CaseInvoiceServiceTest {
    private final ICaseAccessService access = mock(ICaseAccessService.class);
    private final ICaseReviewAccessService reviewers = mock(ICaseReviewAccessService.class);
    private final IUserService users = mock(IUserService.class);
    private final ICaseUserAddressService addressBook = mock(ICaseUserAddressService.class);
    private final CaseInvoiceMapper invoices = mock(CaseInvoiceMapper.class);
    private final CaseContractMapper contracts = mock(CaseContractMapper.class);
    private final CaseInvoiceAllocationMapper allocationMapper = mock(CaseInvoiceAllocationMapper.class);
    private final CaseRecordMapper records = mock(CaseRecordMapper.class);
    private final CaseBusinessActionMapper actions = mock(CaseBusinessActionMapper.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ICaseApplicationNotificationService notifications = mock(ICaseApplicationNotificationService.class);
    private final ISysFilesService files = mock(ISysFilesService.class);
    private final ICaseNumberService numbers = mock(ICaseNumberService.class);
    private final ICaseInvoiceReceiptService receipts = mock(ICaseInvoiceReceiptService.class);
    private final ISysConfigService configs = mock(ISysConfigService.class);
    private final CaseInvoiceServiceImpl service = new CaseInvoiceServiceImpl(
            access, reviewers, users, addressBook, invoices, contracts, allocationMapper, records, actions, jdbc,
            notifications, files, numbers, receipts, configs);
    private final RequestContext context = RequestContext.builder()
            .tenantId("tenant-a").userId("lawyer-a").username("lawyer-a").build();

    @BeforeAll
    static void initializeMetadata() {
        var assistant=new MapperBuilderAssistant(new MybatisConfiguration(),"invoice-test");
        assistant.setCurrentNamespace(CaseInvoiceMapper.class.getName());
        TableInfoHelper.initTableInfo(assistant,CaseInvoice.class);
        TableInfoHelper.initTableInfo(assistant,CaseInvoiceAllocation.class);
        TableInfoHelper.initTableInfo(assistant,CaseContract.class);
        TableInfoHelper.initTableInfo(assistant,CaseRecord.class);
    }

    @BeforeEach
    void prepareInvoiceReview() {
        when(configs.getRetentionRatio(context.getTenantId())).thenReturn(new BigDecimal("0.15"));
        when(allocationMapper.selectList(any())).thenReturn(List.of(agreedAllocation()));
        when(numbers.allocateFileNumber(any(), anyString())).thenReturn("FJN26012001");
        var uploaded = new FileUploadVO();
        uploaded.setFileId("invoice-file");
        uploaded.setRelationId("invoice-file-relation");
        uploaded.setFileName("invoice.pdf");
        uploaded.setFileType("application/pdf");
        when(files.uploadFile(anyString(), any(), any())).thenReturn(uploaded);
    }

    private CaseInvoiceVO review(CaseInvoiceRequest.Review request) {
        MockMultipartFile file = "approve".equals(request.result())
                ? new MockMultipartFile("file", "invoice.pdf", "application/pdf", new byte[]{1}) : null;
        return service.review(request, file, context);
    }

    private CaseInvoiceVO review(CaseInvoiceRequest.Review request, RequestContext ignored) {
        return review(request);
    }

    private CaseInvoiceAllocation agreedAllocation() {
        var allocation = new CaseInvoiceAllocation();
        allocation.setId("allocation-a");
        allocation.setTenantId("tenant-a");
        allocation.setCaseId("case-a");
        allocation.setInvoiceId("invoice-a");
        allocation.setSubjectId("lawyer-a");
        allocation.setConsentStatus("agreed");
        allocation.setPayableTotal(new BigDecimal("66.67"));
        return allocation;
    }

    @Test
    void shouldRequireFullRecipientAddressForCourierApplications() {
        var row = new CaseRecord();
        row.setId("case-a");
        row.setTenantId("tenant-a");
        row.setCaseStatus(CaseRules.CONTRACT_EFFECTIVE);
        row.setRevision(4L);
        when(access.require("case-a", context, true, 4L)).thenReturn(row);
        var permission = new Permission();
        permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant("lawyer-a")).thenReturn(List.of(permission));

        var request = new CaseInvoiceRequest.Apply("case-a", 4L, "party-a", "ID-001", false,
                "联系地址", "13800000000", new BigDecimal("120.00"), "律师费", 1,
                null, null, false, null, null, null, null, "courier", null,
                "收件人", "13800000000", "省", "市", null, "详情地址", null,
                null, null, "ratio", List.of(), null);

        var error = assertThrows(IllegalArgumentException.class, () -> service.apply(request, context));

        assertEquals("请完善快递收件地址", error.getMessage());
        verify(access).requireHandler(row, context);
        verifyNoInteractions(addressBook, invoices, contracts, records, actions, jdbc);
    }

    @Test
    void shouldOfferOnlyReviewedFormalContractsForInvoiceAssociation() {
        var row=caseRecord();
        when(access.require("case-a",context,false,null)).thenReturn(row);
        var permission=new Permission();permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of(permission));
        when(contracts.selectList(any())).thenReturn(List.of());

        service.options("case-a",context);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<CaseContract>> query=ArgumentCaptor.forClass(Wrapper.class);
        verify(contracts).selectList(query.capture());
        String sql=query.getValue().getSqlSegment();
        assertTrue(sql.contains("contract_type"));
        assertTrue(sql.contains("contract_status"));
        var params=((com.baomidou.mybatisplus.core.conditions.AbstractWrapper<?,?,?>)query.getValue()).getParamNameValuePairs();
        assertTrue(params.containsValue("formal"));
        assertTrue(params.containsValue(context.getTenantId()));
    }

    @Test
    void shouldKeepApplicationOptionsUnavailableToFinanceOnlyUsers() {
        when(access.require("case-a", context, false, null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of());

        assertThrows(IllegalArgumentException.class, () -> service.options("case-a", context));

        verifyNoInteractions(addressBook, contracts, receipts, jdbc);
    }

    @Test
    void shouldReturnOnlyMinimalInvoiceReviewOptionsToFinance() {
        when(invoices.selectOne(any())).thenReturn(invoice());
        when(access.require("case-a", context, false, null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(contracts.selectList(any())).thenReturn(List.of());
        when(receipts.availableForInvoice("case-a", "invoice-a", context)).thenReturn(List.of(
                new com.lawoffice.casefile.vo.CaseInvoiceOptionsVO.Receipt(
                        "receipt-a", new BigDecimal("50.00"), "付款人", LocalDateTime.now())));
        when(addressBook.listForCurrentUser(context)).thenReturn(List.of(new com.lawoffice.casefile.vo.CaseInvoiceAddressVO()));

        var result = service.reviewOptions("invoice-a", context);

        assertEquals(1, result.getUnlinkedReceipts().size());
        assertEquals(1, result.getAddresses().size());
        verify(access).require("case-a", context, false, null);
        verify(receipts).availableForInvoice("case-a", "invoice-a", context);
        verifyNoInteractions(jdbc);
    }

    @Test
    void shouldUseFinanceReviewerAddressEntryWhenSavingAddressForInvoiceReview() {
        var request = new com.lawoffice.casefile.req.CaseInvoiceAddressRequest(null, "case-a", "财务收件人",
                "13800000000", "省", "市", "区", "详细地址", null, false);
        var address = new com.lawoffice.casefile.vo.CaseInvoiceAddressVO();
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(addressBook.saveForInvoiceReview(request, context)).thenReturn(address);

        assertSame(address, service.saveAddress(request, context));

        verify(addressBook).saveForInvoiceReview(request, context);
        verify(addressBook, never()).saveForCurrentUser(any(), any());
        verifyNoInteractions(access);
    }

    @Test
    void shouldAllowSingleLeadAllocationWithoutPaymentOrPickupDetails() {
        var row = caseRecord();
        when(access.require("case-a", context, true, 4L)).thenReturn(row);
        var permission = new Permission();
        permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of(permission));
        doAnswer(call -> {
            var rs = mock(java.sql.ResultSet.class);
            when(rs.next()).thenReturn(true);
            when(rs.getString("party_name")).thenReturn("委托人");
            when(rs.getString("party_type")).thenReturn("person");
            return ((org.springframework.jdbc.core.ResultSetExtractor<?>) call.getArgument(1)).extractData(rs);
        }).when(jdbc).query(anyString(), any(org.springframework.jdbc.core.ResultSetExtractor.class), any(), any(), any());
        doAnswer(call -> {
            @SuppressWarnings("unchecked")
            RowMapper<Object> mapper = call.getArgument(1);
            var rs = mock(java.sql.ResultSet.class);
            when(rs.getString("user_id")).thenReturn("lawyer-a");
            when(rs.getString("relation_type")).thenReturn(CaseRules.LEAD);
            when(rs.getString("member_name")).thenReturn("主办律师");
            return List.of(mapper.mapRow(rs, 0));
        }).when(jdbc).query(anyString(), any(RowMapper.class), any(), any());
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(), any())).thenReturn(1);
        when(contracts.selectCount(any())).thenReturn(0L);
        when(records.update(isNull(), any())).thenReturn(1);
        when(receipts.select(any(CaseInvoice.class), eq(List.of("receipt-a")), eq(context)))
                .thenReturn(new BigDecimal("250.00"));

        var request = new CaseInvoiceRequest.Apply("case-a", 4L, "party-a", "11010519491231002X", false,
                "联系地址", "13800000000", new BigDecimal("10.00"), "律师费", 1,
                null, null, true, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, "ratio", List.of(new CaseInvoiceRequest.Allocation(
                "lawyer-a", new BigDecimal("100.0000"), null)), List.of("receipt-a"));

        var result = service.apply(request, context);

        assertEquals(CaseApplicationRules.PENDING, result.getInvoiceStatus());
        ArgumentCaptor<CaseInvoiceAllocation> allocation = ArgumentCaptor.forClass(CaseInvoiceAllocation.class);
        verify(allocationMapper).insert(allocation.capture());
        assertEquals("agreed", allocation.getValue().getConsentStatus());
        assertNotNull(allocation.getValue().getConsentAt());
        assertEquals(new BigDecimal("250.00"), allocation.getValue().getAllocationAmount());
        assertEquals(new BigDecimal("250.00"), result.getInvoiceAmount());
        verify(notifications, never()).sendAllocationConsent(eq(row), anyString(), any(), eq(context));
        verify(notifications).send(eq(row), eq(CaseApplicationRules.INVOICE_BIZ_TYPE), anyString(), anyString(), eq(context));
        verify(receipts).select(any(CaseInvoice.class), eq(List.of("receipt-a")), eq(context));
    }

    @Test
    void shouldRejectAPreliminaryOrUnapprovedContractEvenWhenTheClientPostsItsIdDirectly() throws Exception {
        var row=caseRecord();
        when(access.require("case-a",context,true,4L)).thenReturn(row);
        var permission=new Permission();permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of(permission));
        doAnswer(call -> {
            var rs=mock(java.sql.ResultSet.class);
            when(rs.next()).thenReturn(true);
            when(rs.getString("party_name")).thenReturn("委托人");
            return ((org.springframework.jdbc.core.ResultSetExtractor<?>)call.getArgument(1)).extractData(rs);
        }).when(jdbc).query(anyString(),any(org.springframework.jdbc.core.ResultSetExtractor.class),any(),any(),any());
        when(jdbc.queryForObject(anyString(),eq(Integer.class),any(),any())).thenReturn(1);
        when(contracts.selectCount(any())).thenReturn(0L);
        var request=new CaseInvoiceRequest.Apply("case-a",4L,"party-a","ID-001",false,
                "联系地址","13800000000",new BigDecimal("120.00"),"律师费",1,
                null,null,false,null,null,null,"preliminary-a","pickup","分所",null,null,null,null,null,null,null,null,null,
                "ratio",List.of(),null);

        var rejected=assertThrows(IllegalArgumentException.class,() -> service.apply(request,context));

        assertEquals("关联合同不属于本案或已失效",rejected.getMessage());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<CaseContract>> query=ArgumentCaptor.forClass(Wrapper.class);
        verify(contracts).selectCount(query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("contract_type"));
        var params=((com.baomidou.mybatisplus.core.conditions.AbstractWrapper<?,?,?>)query.getValue()).getParamNameValuePairs();
        assertTrue(params.containsValue("formal"));
        verifyNoInteractions(invoices,records,actions,notifications);
    }

    @Test
    void shouldKeepTheFullIdentityNumberOutOfOtherCaseViewersDetails() {
        var invoice=invoice();invoice.setApplicantUserId("another-handler");invoice.setIdentityNumber("sensitive-id");
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(access.require("case-a",context,false,null)).thenReturn(caseRecord());

        assertNull(service.detail("invoice-a",context).getIdentityNumber());
        invoice.setApplicantUserId(context.getUserId());
        assertEquals("sensitive-id",service.detail("invoice-a",context).getIdentityNumber());
        invoice.setApplicantUserId("another-handler");when(reviewers.isFinanceManager(context)).thenReturn(true);
        assertEquals("sensitive-id",service.detail("invoice-a",context).getIdentityNumber());
    }

    @Test
    void shouldRequireTheCurrentTenantFinanceRoleForReview() {
        when(invoices.selectOne(any())).thenReturn(invoice());
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());

        assertThrows(IllegalArgumentException.class,() -> review(new CaseInvoiceRequest.Review("invoice-a",0L,"approve",null),context));

        verify(invoices,never()).update(isNull(),any());
        verifyNoInteractions(notifications,records,actions);
    }

    @Test
    void shouldRejectAnUnknownOrOtherTenantInvoiceBeforeResolvingTheCase() {
        assertThrows(IllegalArgumentException.class,() -> service.detail("other-tenant-id",context));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<CaseInvoice>> query=ArgumentCaptor.forClass(Wrapper.class);
        verify(invoices).selectOne(query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("tenant_id"));
        var params=((com.baomidou.mybatisplus.core.conditions.AbstractWrapper<?,?,?>)query.getValue()).getParamNameValuePairs();
        assertTrue(params.containsValue(context.getTenantId()));
        verifyNoInteractions(access,notifications);
    }

    @Test
    void shouldRequireARejectionReasonAndRejectAStaleApplicationRevision() {
        when(invoices.selectOne(any())).thenReturn(invoice());
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);

        assertThrows(IllegalArgumentException.class,() -> review(new CaseInvoiceRequest.Review("invoice-a",0L,"reject","  "),context));
        assertThrows(IllegalArgumentException.class,() -> review(new CaseInvoiceRequest.Review("invoice-a",1L,"approve",null),context));

        verify(invoices,never()).update(isNull(),any());
        verifyNoInteractions(notifications,records,actions);
    }

    @Test
    void shouldRequireCompleteIssueInfoBeforeApproval() {
        when(invoices.selectOne(any())).thenReturn(invoice());
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);

        var missingNumber = assertThrows(IllegalArgumentException.class, () -> review(
                new CaseInvoiceRequest.Review("invoice-a",0L,"approve",null,null,"company",LocalDateTime.now()),context));
        var invalidTicketType = assertThrows(IllegalArgumentException.class, () -> review(
                new CaseInvoiceRequest.Review("invoice-a",0L,"approve",null,"INV-001","invalid",LocalDateTime.now()),context));
        var missingIssueTime = assertThrows(IllegalArgumentException.class, () -> review(
                new CaseInvoiceRequest.Review("invoice-a",0L,"approve",null,"INV-001","company",null),context));

        assertEquals("请填写发票号码", missingNumber.getMessage());
        assertEquals("请选择有效的票据类型", invalidTicketType.getMessage());
        assertEquals("请填写开票时间", missingIssueTime.getMessage());
        verify(invoices,never()).update(isNull(),any());
        verifyNoInteractions(notifications,records,actions);
    }

    @Test
    void shouldRequireInvoiceFileBeforeApproving() {
        when(invoices.selectOne(any())).thenReturn(invoice());
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(invoices.selectCount(any())).thenReturn(0L);

        var error = assertThrows(IllegalArgumentException.class, () -> service.review(
                new CaseInvoiceRequest.Review("invoice-a",0L,"approve",null,"INV-001","company",LocalDateTime.now()),
                null, context));

        assertEquals("审核通过时须上传不超过20MB的发票文件",error.getMessage());
        verify(invoices,never()).update(isNull(),any());
        verifyNoInteractions(notifications,records,actions);
    }

    @Test
    void shouldRejectTheInvoiceWithoutRequiringIssueInfo() {
        var invoice = invoice();
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(reviewers.operatorName(context)).thenReturn("财务主管");
        when(invoices.update(isNull(),any())).thenReturn(1);
        when(records.update(isNull(),any())).thenReturn(1);

        var result = review(new CaseInvoiceRequest.Review("invoice-a",0L,"reject","退回修改"),context);

        assertEquals(CaseApplicationRules.REJECTED,result.getInvoiceStatus());
        assertNull(result.getInvoiceNumber());
        assertNull(result.getTicketType());
        assertNull(result.getIssuedAt());
        verify(invoices,never()).selectCount(any());
    }

    @Test
    void shouldSaveOptionalFinanceSupplementWhenRejecting() {
        var invoice = invoice();
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(reviewers.operatorName(context)).thenReturn("财务主管");
        when(invoices.update(isNull(),any())).thenReturn(1);
        when(records.update(isNull(),any())).thenReturn(1);

        var result = review(new CaseInvoiceRequest.Review("invoice-a",0L,"reject","退回修改",
                null,null,null,true,"付款人甲",null,"finance@example.com",null,null,null,
                null,null,null,null,null,null,null,null));

        assertTrue(result.getPaid());
        assertEquals("付款人甲",result.getPayer());
        assertEquals("finance@example.com",result.getEmail());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<CaseInvoice>> update = ArgumentCaptor.forClass(Wrapper.class);
        verify(invoices).update(isNull(),update.capture());
        assertTrue(update.getValue().getSqlSet().contains("payer"));
        assertTrue(update.getValue().getSqlSet().contains("email"));
    }

    @Test
    void shouldClearPaymentDetailsAndSelectedReceiptsWhenFinanceMarksInvoiceUnpaid() {
        var invoice = invoice();
        invoice.setPaid(true);
        invoice.setPayer("旧付款人");
        invoice.setPaidAt(java.time.LocalDate.now());
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(reviewers.operatorName(context)).thenReturn("财务主管");
        when(invoices.update(isNull(),any())).thenReturn(1);
        when(records.update(isNull(),any())).thenReturn(1);

        var result = review(new CaseInvoiceRequest.Review("invoice-a",0L,"reject","退回修改",
                null,null,null,false,"旧付款人",java.time.LocalDate.now(),null,null,null,null,
                null,null,null,null,null,null,null,null));

        assertFalse(result.getPaid());
        assertNull(result.getPayer());
        assertNull(result.getPaidAt());
        verify(receipts).select(same(invoice), eq(List.of()), eq(context));
    }

    @Test
    void shouldRejectDuplicateInvoiceNumberBeforeApproval() {
        when(invoices.selectOne(any())).thenReturn(invoice());
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(invoices.selectCount(any())).thenReturn(1L);

        var error = assertThrows(IllegalArgumentException.class, () -> review(
                new CaseInvoiceRequest.Review("invoice-a",0L,"approve",null,"INV-DUPLICATE","personal",LocalDateTime.now()),context));

        assertEquals("该发票号码已被使用", error.getMessage());
        verify(invoices,never()).update(isNull(),any());
        verifyNoInteractions(notifications,records,actions);
    }

    @Test
    void shouldTranslateConcurrentInvoiceNumberConflictDuringApproval() {
        when(invoices.selectOne(any())).thenReturn(invoice());
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(invoices.selectCount(any())).thenReturn(0L);
        when(invoices.update(isNull(),any())).thenThrow(new org.springframework.dao.DuplicateKeyException("unique invoice number"));

        var error = assertThrows(IllegalArgumentException.class, () -> review(
                new CaseInvoiceRequest.Review("invoice-a",0L,"approve",null,"INV-RACE","company",LocalDateTime.now()),context));

        assertEquals("该发票号码已被使用", error.getMessage());
        verifyNoInteractions(notifications,records,actions);
    }

    @Test
    void shouldIssueInvoiceAtomicallyWithSuccessfulReview() {
        var invoice=invoice();
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(reviewers.operatorName(context)).thenReturn("财务主管");
        when(invoices.update(isNull(),any())).thenReturn(1);
        when(records.update(isNull(),any())).thenReturn(1);

        LocalDateTime issuedAt = LocalDateTime.of(2026, 12, 6, 10, 30);
        var result=review(new CaseInvoiceRequest.Review(
                "invoice-a",0L,"approve","  同意  "," INV-2026-001 ","company",issuedAt),context);

        assertEquals(CaseApplicationRules.INVOICE_ISSUED,result.getInvoiceStatus());
        assertEquals("INV-2026-001",result.getInvoiceNumber());
        assertEquals("company",result.getTicketType());
        assertEquals(issuedAt,result.getIssuedAt());
        assertEquals(1L,result.getRevision());
        assertEquals("同意",result.getReviewComment());
        assertEquals(new BigDecimal("0.15"),result.getRetentionRatio());
        var updatedAllocation = ArgumentCaptor.forClass(CaseInvoiceAllocation.class);
        verify(allocationMapper).updateById(updatedAllocation.capture());
        assertEquals(new BigDecimal("10.00"),updatedAllocation.getValue().getReservePayable());
        verify(receipts).bindApproved(invoice, context);
        assertFalse(result.getCanReview());
        assertThrows(IllegalArgumentException.class,() -> review(new CaseInvoiceRequest.Review("invoice-a",0L,"reject","重复审核"),context));
        verify(invoices,times(1)).update(isNull(),any());
        verify(notifications,times(1)).complete("case_invoice_application","invoice-a",context);
        verify(actions,times(1)).insert(any(com.lawoffice.casefile.entity.CaseBusinessAction.class));
    }

    @Test
    void shouldAllowFinanceManagerToIssueAndCorrectApprovedInvoices() {
        var invoice = invoice();
        invoice.setInvoiceStatus(CaseApplicationRules.APPROVED);
        invoice.setRevision(2L);
        var row = caseRecord();
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(access.require("case-a", context, true, null)).thenReturn(row);
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(invoices.selectCount(any())).thenReturn(0L);
        when(invoices.update(isNull(), any())).thenReturn(1);
        when(records.update(isNull(), any())).thenReturn(1);

        var firstIssueAt = LocalDateTime.of(2026, 12, 5, 10, 30);
        var issued = service.updateIssueInfo(new CaseInvoiceRequest.IssueInfo(
                "invoice-a", 2L, " INV-2026-001 ", "company", firstIssueAt), null, context);

        assertEquals("INV-2026-001", issued.getInvoiceNumber());
        assertEquals("company", issued.getTicketType());
        assertEquals(firstIssueAt, issued.getIssuedAt());
        assertEquals(CaseApplicationRules.INVOICE_ISSUED, issued.getInvoiceStatus());
        assertEquals(3L, issued.getRevision());
        assertTrue(issued.getCanEditIssueInfo());

        var correctionTime = LocalDateTime.of(2026, 12, 6, 12, 35);
        var corrected = service.updateIssueInfo(new CaseInvoiceRequest.IssueInfo(
                "invoice-a", 3L, "INV-2026-002", "personal", correctionTime), null, context);

        assertEquals("INV-2026-002", corrected.getInvoiceNumber());
        assertEquals("personal", corrected.getTicketType());
        assertEquals(correctionTime, corrected.getIssuedAt());
        assertEquals(4L, corrected.getRevision());
        ArgumentCaptor<CaseBusinessAction> action = ArgumentCaptor.forClass(CaseBusinessAction.class);
        verify(actions, times(2)).insert(action.capture());
        assertTrue(action.getAllValues().stream().allMatch(item ->
                CaseRules.ACTION_INVOICE_ISSUE_INFO_UPDATE.equals(item.getActionCode())));
        verify(records, times(2)).update(isNull(), any());
    }

    @Test
    void shouldReplaceTheInvoiceFileAndKeepItOnSubsequentMetadataEdits() {
        var invoice = invoice();
        invoice.setInvoiceStatus(CaseApplicationRules.INVOICE_ISSUED);
        var previous = new FileUploadVO();
        previous.setRelationId("old-relation");
        previous.setBizPurpose(CaseRules.INVOICE_FILE_PURPOSE);
        invoice.setFileRelationId(previous.getRelationId());
        var replacement = new FileUploadVO();
        replacement.setRelationId("new-relation");
        replacement.setFileName("corrected.pdf");
        replacement.setFileId("corrected-file");
        replacement.setBizPurpose(CaseRules.INVOICE_FILE_PURPOSE);
        var file = new MockMultipartFile("file", "corrected.pdf", "application/pdf", new byte[]{1});
        var row = caseRecord();
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(access.require("case-a", context, true, null)).thenReturn(row);
        when(access.require("case-a", context, false, null)).thenReturn(row);
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(files.uploadFile(eq(context.getUsername()), same(file), any())).thenReturn(replacement);
        when(files.listFilesByBiz(CaseRules.BIZ_TYPE, "case-a"))
                .thenReturn(List.of(previous, replacement), List.of(replacement));
        when(invoices.update(isNull(), any())).thenReturn(1);
        when(records.update(isNull(), any())).thenReturn(1);
        var issuedAt = LocalDateTime.of(2026, 12, 9, 12, 0);

        var update = service.updateIssueInfo(new CaseInvoiceRequest.IssueInfo(
                "invoice-a", 0L, "INV-001", "company", issuedAt), file, context);
        assertTrue(update.getCanDownload());
        assertEquals("corrected.pdf", update.getInvoiceFileName());
        assertEquals("corrected-file", service.requireDownload("invoice-a", context).getFileId());
        var metadataUpdate = service.updateIssueInfo(new CaseInvoiceRequest.IssueInfo(
                "invoice-a", 1L, "INV-002", "personal", issuedAt), null, context);
        assertEquals("new-relation", metadataUpdate.getFileRelationId());
        verify(files).unbindFile(context.getUsername(), "old-relation");
        verify(files, never()).unbindFile(context.getUsername(), "new-relation");
        verify(files).uploadFile(anyString(), any(), any());
    }

    @Test
    void shouldKeepOldFileIfReplacementFails() {
        var invoice = invoice();
        invoice.setInvoiceStatus(CaseApplicationRules.INVOICE_ISSUED);
        invoice.setFileRelationId("old-relation");
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(access.require("case-a", context, true, null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        var request = new CaseInvoiceRequest.IssueInfo("invoice-a", 0L, "INV-001", "company", LocalDateTime.now());
        var file = new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0]);
        assertThrows(IllegalArgumentException.class, () -> service.updateIssueInfo(request, file, context));
        assertEquals("old-relation", invoice.getFileRelationId());
        verifyNoInteractions(files, numbers, records, actions);
        verify(invoices, never()).update(isNull(), any());
    }

    @Test
    void shouldRejectIssueInfoUpdatesFromNonFinanceUsersAndPendingApplications() {
        when(invoices.selectOne(any())).thenReturn(invoice());
        when(access.require("case-a", context, true, null)).thenReturn(caseRecord());

        assertThrows(IllegalArgumentException.class, () -> service.updateIssueInfo(
                new CaseInvoiceRequest.IssueInfo("invoice-a", 0L, "INV-001", "company",
                        LocalDateTime.of(2026, 12, 6, 12, 0)), null, context));

        when(reviewers.isFinanceManager(context)).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.updateIssueInfo(
                new CaseInvoiceRequest.IssueInfo("invoice-a", 0L, "INV-001", "company",
                        LocalDateTime.of(2026, 12, 6, 12, 0)), null, context));

        verify(invoices, never()).update(isNull(), any());
        verify(invoices, never()).selectCount(any());
        verifyNoInteractions(records, actions, notifications);
    }

    @Test
    void shouldExposeIssueInfoCapabilityOnlyToFinanceManagersForApprovedOrIssuedInvoices() {
        var invoice = invoice();
        invoice.setInvoiceStatus(CaseApplicationRules.APPROVED);
        when(invoices.selectList(any())).thenReturn(List.of(invoice));
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(access.require("case-a", context, false, null)).thenReturn(caseRecord());
        when(allocationMapper.selectList(any())).thenReturn(List.of());

        when(reviewers.isFinanceManager(context)).thenReturn(true);
        assertTrue(service.list("case-a", context).get(0).getCanEditIssueInfo());
        assertTrue(service.detail("invoice-a", context).getCanEditIssueInfo());

        when(reviewers.isFinanceManager(context)).thenReturn(false);
        assertFalse(service.detail("invoice-a", context).getCanEditIssueInfo());

        invoice.setInvoiceStatus(CaseApplicationRules.PENDING);
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        assertFalse(service.detail("invoice-a", context).getCanEditIssueInfo());
    }

    @ParameterizedTest
    @CsvSource({"co-user, co_lawyer", "assistant-user, legal_assistant", "sales-user, business_manager"})
    void shouldExposeInvoiceAndOnlyTheCurrentUsersAllocationToCaseCollaborators(String userId, String relationType) {
        RequestContext viewer = RequestContext.builder()
                .tenantId("tenant-a").userId(userId).username(userId).build();
        CaseRecord row = caseRecord();
        CaseInvoice invoice = invoice();
        invoice.setInvoiceAmount(new BigDecimal("100.00"));
        invoice.setFileRelationId("invoice-file-relation");
        CaseInvoiceAllocation own = agreedAllocation();
        own.setId("allocation-" + userId);
        own.setSubjectId(userId);
        own.setAllocationRatio(new BigDecimal("12.3456"));
        own.setSubjectType(relationType);
        CaseInvoiceAllocation other = agreedAllocation();

        when(access.require("case-a", viewer, false, null)).thenReturn(row);
        when(invoices.selectList(any())).thenReturn(List.of(invoice));
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(reviewers.isFinanceManager(viewer)).thenReturn(false);
        when(users.isCurrentTenantAdministrator(userId)).thenReturn(false);
        when(jdbc.queryForObject(argThat(sql -> sql != null && sql.contains("relation_type='lead_lawyer'")), eq(Integer.class),
                eq("tenant-a"), eq("case-a"), eq(userId))).thenReturn(0);
        when(jdbc.queryForObject(argThat(sql -> sql != null && sql.contains("'" + relationType + "'")),
                eq(Integer.class), eq("tenant-a"), eq("case-a"), eq(userId))).thenReturn(1);
        when(allocationMapper.selectList(any())).thenAnswer(call -> {
            var query = (com.baomidou.mybatisplus.core.conditions.AbstractWrapper<?, ?, ?>) call.getArgument(0);
            boolean filtersByViewer = query.getSqlSegment().contains("subject_id")
                    && query.getParamNameValuePairs().containsValue(userId);
            return filtersByViewer ? List.of(own) : List.of(own, other);
        });

        CaseInvoiceVO listed = service.list("case-a", viewer).get(0);
        CaseInvoiceVO detailed = service.detail("invoice-a", viewer);

        for (CaseInvoiceVO result : List.of(listed, detailed)) {
            assertEquals("invoice-a", result.getId());
            assertEquals(new BigDecimal("100.00"), result.getInvoiceAmount());
            assertEquals(1, result.getAllocations().size());
            assertEquals(userId, result.getAllocations().get(0).getSubjectId());
            assertEquals(new BigDecimal("12.3456"), result.getAllocations().get(0).getAllocationRatio());
            assertFalse(result.getCanReview());
            assertNull(result.getFileRelationId());
        }
        verify(allocationMapper, times(2)).selectList(any());
        verifyNoInteractions(files);
    }

    @Test
    void shouldStopWhenAConcurrentReviewerWinsTheConditionalUpdate() {
        when(invoices.selectOne(any())).thenReturn(invoice());
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(invoices.update(isNull(),any())).thenReturn(0);

        assertThrows(IllegalArgumentException.class,() -> review(new CaseInvoiceRequest.Review(
                "invoice-a",0L,"approve",null,"INV-2026-001","personal",LocalDateTime.now()),context));

        verifyNoInteractions(notifications,records,actions);
    }

    @Test
    void shouldNotAllowFinanceApprovalUntilEveryAllocationIsConfirmed() {
        var allocation = new CaseInvoiceAllocation();
        allocation.setConsentStatus("pending");
        when(invoices.selectOne(any())).thenReturn(invoice());
        when(access.require("case-a",context,true,null)).thenReturn(caseRecord());
        when(reviewers.isFinanceManager(context)).thenReturn(true);
        when(allocationMapper.selectList(any())).thenReturn(List.of(allocation));

        var error = assertThrows(IllegalArgumentException.class, () ->
                review(new CaseInvoiceRequest.Review(
                        "invoice-a",0L,"approve",null,"INV-2026-001","personal",LocalDateTime.now()),context));

        assertEquals("发票分配人员尚未全部确认，不能审核通过", error.getMessage());
        verify(invoices,never()).update(isNull(),any());
        verifyNoInteractions(notifications,records,actions);
    }

    @Test
    void shouldSaveAmountAllocationsAndNotifyOnlyOtherAssignees() throws Exception {
        var row = caseRecord();
        when(access.require("case-a",context,true,4L)).thenReturn(row);
        var permission = new Permission();
        permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of(permission));
        doAnswer(call -> {
            var rs = mock(java.sql.ResultSet.class);
            when(rs.next()).thenReturn(true);
            when(rs.getString("party_name")).thenReturn("委托人");
            return ((org.springframework.jdbc.core.ResultSetExtractor<?>) call.getArgument(1)).extractData(rs);
        }).when(jdbc).query(anyString(),any(org.springframework.jdbc.core.ResultSetExtractor.class),any(),any(),any());
        when(jdbc.queryForObject(anyString(),eq(Integer.class),any(),any())).thenReturn(1);
        doAnswer(call -> {
            @SuppressWarnings("unchecked")
            RowMapper<Object> mapper = call.getArgument(1);
            var rs = mock(java.sql.ResultSet.class);
            when(rs.getString("user_id")).thenReturn("lawyer-a");
            when(rs.getString("relation_type")).thenReturn("lead_lawyer");
            when(rs.getString("member_name")).thenReturn("主办律师");
            Object first = mapper.mapRow(rs, 0);
            when(rs.getString("user_id")).thenReturn("assistant-b");
            when(rs.getString("relation_type")).thenReturn("legal_assistant");
            when(rs.getString("member_name")).thenReturn("律师助理");
            Object second = mapper.mapRow(rs, 1);
            return List.of(first, second);
        }).when(jdbc).query(anyString(),any(RowMapper.class),any(),any());
        when(allocationMapper.selectList(any())).thenReturn(List.of());
        when(records.update(isNull(),any())).thenReturn(1);

        var request = new CaseInvoiceRequest.Apply("case-a",4L,"party-a","ID-001",false,
                "联系地址","13800000000",new BigDecimal("100.00"),"律师费",1,
                null,null,null,null,null,null,null,null,null,null,null,null,null,null,null,null,null,null,
                "amount",List.of(
                new CaseInvoiceRequest.Allocation("lawyer-a",null,new BigDecimal("33.33")),
                new CaseInvoiceRequest.Allocation("assistant-b",null,new BigDecimal("66.67"))),null);

        service.apply(request,context);

        ArgumentCaptor<CaseInvoiceAllocation> saved = ArgumentCaptor.forClass(CaseInvoiceAllocation.class);
        verify(allocationMapper,times(2)).insert(saved.capture());
        assertEquals(new BigDecimal("33.33"),saved.getAllValues().get(0).getAllocationAmount());
        assertEquals(new BigDecimal("66.67"),saved.getAllValues().get(1).getAllocationAmount());
        assertEquals(new BigDecimal("33.3300"),saved.getAllValues().get(0).getAllocationRatio());
        assertEquals(new BigDecimal("66.6700"),saved.getAllValues().get(1).getAllocationRatio());
        assertEquals("agreed",saved.getAllValues().get(0).getConsentStatus());
        assertEquals("pending",saved.getAllValues().get(1).getConsentStatus());
        assertEquals(new BigDecimal("0.00"),saved.getAllValues().get(0).getReservePayable());
        assertEquals(new BigDecimal("0.00"),saved.getAllValues().get(1).getReservePayable());
        verify(notifications,never()).send(any(CaseRecord.class), eq("case_invoice_application"),
                anyString(), anyString(), eq(context));
        ArgumentCaptor<CaseInvoiceAllocation> notified = ArgumentCaptor.forClass(CaseInvoiceAllocation.class);
        verify(notifications).sendAllocationConsent(eq(row),anyString(),notified.capture(),eq(context));
        assertEquals(List.of("assistant-b"),notified.getAllValues().stream()
                .map(CaseInvoiceAllocation::getSubjectId).toList());
    }

    @Test
    void shouldReturnTheWholeInvoiceToItsLeadWhenAnyAssigneeRejects() {
        var row = caseRecord();
        var invoice = invoice();
        var own = allocation("allocation-own", "lawyer-a", CaseRules.CO, "pending", "30.00");
        var other = allocation("allocation-other", "assistant-b", CaseRules.ASSIST, "pending", "20.00");
        var lead = allocation("allocation-lead", "lead-lawyer", CaseRules.LEAD, "agreed", "50.00");
        when(allocationMapper.selectOne(any())).thenReturn(own);
        when(allocationMapper.selectList(any())).thenReturn(List.of(own, other, lead));
        when(allocationMapper.updateById(own)).thenReturn(1);
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(invoices.selectList(any())).thenReturn(List.of(invoice));
        when(invoices.update(isNull(), any())).thenReturn(1);
        when(access.require("case-a", context, true, null)).thenReturn(row);
        when(records.update(isNull(), any())).thenReturn(1);
        when(jdbc.queryForList(anyString(), eq(String.class), any(), any())).thenReturn(List.of("lead-lawyer"));

        var result = service.confirmAllocation(
                new CaseInvoiceRequest.ConfirmAllocation(own.getId(), "rejected", "  请调整比例  "), context);

        assertEquals("rejected", result.getInvoiceStatus());
        assertEquals(1L, result.getRevision());
        assertEquals("rejected", own.getConsentStatus());
        assertEquals("请调整比例", own.getConsentComment());
        assertNotNull(own.getConsentAt());
        assertFalse(result.getCanConfirmAllocation());
        assertFalse(result.getCanReview());
        assertTrue(result.getAllocations().stream().noneMatch(item -> Boolean.TRUE.equals(item.getCanConfirm())));
        verify(notifications, atLeastOnce()).completeAllocationConsent(own, context);
        verify(notifications).completeAllocationConsent(other, context);
        verify(notifications).completeAllocationConsent(lead, context);
        verify(notifications).complete(CaseApplicationRules.INVOICE_BIZ_TYPE, invoice.getId(), context);
        verify(notifications).sendAllocationAdjustment(row, invoice.getId(), "lead-lawyer", context);
        verify(notifications, never()).send(any(), anyString(), anyString(), anyString(), any());
        var action = ArgumentCaptor.forClass(CaseBusinessAction.class);
        verify(actions).insert(action.capture());
        assertEquals("invoice_allocation_rejected", action.getValue().getActionCode());
        assertEquals(own.getId(), action.getValue().getRelatedId());
    }

    @Test
    void shouldRejectFurtherConsentAfterAnInvoiceAllocationWasReturned() {
        var invoice = invoice();
        invoice.setInvoiceStatus("rejected");
        var own = allocation("allocation-own", "lawyer-a", CaseRules.CO, "pending", "30.00");
        when(allocationMapper.selectOne(any())).thenReturn(own);
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(access.require("case-a", context, true, null)).thenReturn(caseRecord());

        assertThrows(IllegalArgumentException.class, () -> service.confirmAllocation(
                new CaseInvoiceRequest.ConfirmAllocation(own.getId(), "agreed", null), context));

        verify(allocationMapper, never()).updateById(any());
        verify(invoices, never()).update(isNull(), any());
        verifyNoInteractions(notifications, actions, records);
    }

    @ParameterizedTest
    @CsvSource({
            "1,true,contract_effective,true",
            "0,true,contract_effective,false",
            "1,false,contract_effective,false",
            "1,true,closed,false"
    })
    void shouldExposeAllocationResubmissionOnlyToAnEditableLeadInAnAllowedCaseStatus(
            int leadCount, boolean canEdit, String caseStatus, boolean expected) {
        var row = caseRecord();
        row.setCaseStatus(caseStatus);
        var invoice = returnedInvoice();
        when(access.require("case-a", context, false, null)).thenReturn(row);
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(invoices.selectList(any())).thenReturn(List.of(invoice));
        when(allocationMapper.selectList(any())).thenReturn(List.of(
                allocation("previous-lead", "lawyer-a", CaseRules.LEAD, "agreed", "50.00"),
                allocation("previous-assistant", "assistant-b", CaseRules.ASSIST, "rejected", "50.00")));
        var permission = new Permission();
        permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId()))
                .thenReturn(canEdit ? List.of(permission) : List.of());
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(), any(), any())).thenReturn(leadCount);

        assertEquals(expected, service.detail("invoice-a", context).getCanResubmitAllocation());
    }

    @Test
    void shouldStartANewAllocationRoundAndRequireEveryOtherAssigneeToConfirmAgain() throws Exception {
        var invoice = returnedInvoice();
        var previous = prepareAllocationResubmission(invoice);
        var active = new ArrayList<>(previous);
        when(allocationMapper.selectList(any())).thenAnswer(call -> new ArrayList<>(active));
        doAnswer(call -> {
            active.clear();
            return 2;
        }).when(allocationMapper).update(isNull(), any());
        doAnswer(call -> {
            active.add(call.getArgument(0));
            return 1;
        }).when(allocationMapper).insert(any(CaseInvoiceAllocation.class));

        var result = service.resubmitAllocation(resubmitRequest(1L), context);

        assertEquals("pending", result.getInvoiceStatus());
        assertEquals(2L, result.getRevision());
        assertFalse(result.getCanResubmitAllocation());
        assertEquals(2, result.getAllocations().size());
        var saved = ArgumentCaptor.forClass(CaseInvoiceAllocation.class);
        verify(allocationMapper, times(2)).insert(saved.capture());
        var lead = saved.getAllValues().get(0);
        var assistant = saved.getAllValues().get(1);
        assertEquals("lawyer-a", lead.getSubjectId());
        assertEquals("agreed", lead.getConsentStatus());
        assertEquals(new BigDecimal("60.00"), lead.getAllocationAmount());
        assertEquals("assistant-b", assistant.getSubjectId());
        assertEquals("pending", assistant.getConsentStatus());
        assertNull(assistant.getConsentAt());
        assertNull(assistant.getConsentComment());
        assertEquals(new BigDecimal("40.00"), assistant.getAllocationAmount());
        assertTrue(saved.getAllValues().stream().noneMatch(item -> previous.stream()
                .anyMatch(old -> old.getId().equals(item.getId()))));
        assertTrue(saved.getAllValues().stream().allMatch(item -> "tenant-a".equals(item.getTenantId())
                && "case-a".equals(item.getCaseId()) && "invoice-a".equals(item.getInvoiceId())));
        verify(notifications).sendAllocationConsent(any(CaseRecord.class), eq("invoice-a"), eq(assistant), eq(context));
        verify(notifications, never()).sendAllocationConsent(any(), anyString(), eq(lead), any());
        verify(notifications, never()).send(any(), anyString(), anyString(), anyString(), any());
        verify(notifications).complete(CaseApplicationRules.INVOICE_BIZ_TYPE, "invoice-a", context);
        verify(receipts).select(invoice, List.of(), context);
        var action = ArgumentCaptor.forClass(CaseBusinessAction.class);
        verify(actions).insert(action.capture());
        assertEquals(CaseApplicationRules.INVOICE_ALLOCATION_RESUBMIT, action.getValue().getActionCode());
    }

    @Test
    void shouldSendTheResubmissionDirectlyToFinanceWhenOnlyTheLeadIsAllocated() throws Exception {
        var invoice = returnedInvoice();
        prepareAllocationResubmission(invoice);

        service.resubmitAllocation(new CaseInvoiceRequest.ResubmitAllocation("invoice-a", 1L, "ratio", List.of(
                new CaseInvoiceRequest.Allocation("lawyer-a", new BigDecimal("100"), null))), context);

        var saved = ArgumentCaptor.forClass(CaseInvoiceAllocation.class);
        verify(allocationMapper).insert(saved.capture());
        assertEquals("agreed", saved.getValue().getConsentStatus());
        assertEquals(new BigDecimal("100.00"), saved.getValue().getAllocationAmount());
        verify(notifications, never()).sendAllocationConsent(any(), anyString(), any(), any());
        verify(notifications).send(any(CaseRecord.class), eq(CaseApplicationRules.INVOICE_BIZ_TYPE),
                eq("invoice-a"), eq("发票申请审核"), eq(context));
    }

    @Test
    void shouldRejectAnOutdatedAllocationResubmissionBeforeChangingTheRound() throws Exception {
        prepareAllocationResubmission(returnedInvoice());

        assertThrows(IllegalArgumentException.class, () -> service.resubmitAllocation(resubmitRequest(0L), context));

        verify(allocationMapper, never()).update(isNull(), any());
        verify(allocationMapper, never()).insert(any(CaseInvoiceAllocation.class));
        verify(invoices, never()).update(isNull(), any());
        verifyNoInteractions(notifications, actions, records, receipts);
    }

    @ParameterizedTest
    @CsvSource({"pending,rejected", "rejected,agreed"})
    void shouldOnlyResubmitInvoicesReturnedByAnAllocationAssignee(String invoiceStatus, String consentStatus) throws Exception {
        var invoice = returnedInvoice();
        invoice.setInvoiceStatus(invoiceStatus);
        var previous = prepareAllocationResubmission(invoice);
        previous.get(1).setConsentStatus(consentStatus);

        assertThrows(IllegalArgumentException.class, () -> service.resubmitAllocation(resubmitRequest(1L), context));

        verify(allocationMapper, never()).update(isNull(), any());
        verify(allocationMapper, never()).insert(any(CaseInvoiceAllocation.class));
        verify(invoices, never()).update(isNull(), any());
        verifyNoInteractions(notifications, actions, records, receipts);
    }

    @Test
    void shouldRequireTheLeadLawyerAndCaseEditPermissionToResubmitAllocations() throws Exception {
        prepareAllocationResubmission(returnedInvoice());
        doThrow(new IllegalArgumentException("仅本案主办律师可操作")).when(access)
                .requireHandler(any(CaseRecord.class), eq(context));

        assertThrows(IllegalArgumentException.class, () -> service.resubmitAllocation(resubmitRequest(1L), context));
        doNothing().when(access).requireHandler(any(CaseRecord.class), eq(context));
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of());
        assertThrows(IllegalArgumentException.class, () -> service.resubmitAllocation(resubmitRequest(1L), context));

        verify(allocationMapper, never()).update(isNull(), any());
        verify(allocationMapper, never()).insert(any(CaseInvoiceAllocation.class));
        verify(invoices, never()).update(isNull(), any());
        verifyNoInteractions(notifications, actions, records, receipts);
    }

    @Test
    void shouldValidateAllocationTotalsBeforeReplacingThePreviousRound() throws Exception {
        prepareAllocationResubmission(returnedInvoice());
        var request = new CaseInvoiceRequest.ResubmitAllocation("invoice-a", 1L, "ratio", List.of(
                new CaseInvoiceRequest.Allocation("lawyer-a", new BigDecimal("50"), null),
                new CaseInvoiceRequest.Allocation("assistant-b", new BigDecimal("40"), null)));

        assertThrows(IllegalArgumentException.class, () -> service.resubmitAllocation(request, context));

        verify(allocationMapper, never()).update(isNull(), any());
        verify(allocationMapper, never()).insert(any(CaseInvoiceAllocation.class));
        verify(invoices, never()).update(isNull(), any());
        verifyNoInteractions(notifications, actions, records, receipts);
    }

    @Test
    void shouldRecheckTheOriginalReceiptsBeforeReplacingThePreviousRound() throws Exception {
        var invoice = returnedInvoice();
        prepareAllocationResubmission(invoice);
        when(receipts.selected(invoice)).thenReturn(List.of("receipt-a"));
        when(receipts.select(invoice, List.of("receipt-a"), context))
                .thenThrow(new IllegalArgumentException("所选收费已关联发票"));

        assertThrows(IllegalArgumentException.class, () -> service.resubmitAllocation(resubmitRequest(1L), context));

        verify(allocationMapper, never()).update(isNull(), any());
        verify(allocationMapper, never()).insert(any(CaseInvoiceAllocation.class));
        verify(invoices, never()).update(isNull(), any());
        verifyNoInteractions(notifications, actions, records);
    }

    @Test
    void shouldRejectResubmissionWhenTheSelectedReceiptTotalHasChanged() throws Exception {
        var invoice = returnedInvoice();
        prepareAllocationResubmission(invoice);
        when(receipts.selected(invoice)).thenReturn(List.of("receipt-a"));
        when(receipts.select(invoice, List.of("receipt-a"), context)).thenReturn(new BigDecimal("99.00"));

        assertThrows(IllegalArgumentException.class, () -> service.resubmitAllocation(resubmitRequest(1L), context));

        verify(allocationMapper, never()).update(isNull(), any());
        verify(allocationMapper, never()).insert(any(CaseInvoiceAllocation.class));
        verify(invoices, never()).update(isNull(), any());
        verifyNoInteractions(notifications, actions, records);
    }

    private List<CaseInvoiceAllocation> prepareAllocationResubmission(CaseInvoice invoice) throws Exception {
        when(invoices.selectOne(any())).thenReturn(invoice);
        when(invoices.selectList(any())).thenReturn(List.of(invoice));
        when(invoices.update(isNull(), any())).thenReturn(1);
        when(access.require("case-a", context, true, null)).thenReturn(caseRecord());
        var permission = new Permission();
        permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of(permission));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(), any(), any())).thenReturn(1);
        doAnswer(call -> {
            @SuppressWarnings("unchecked")
            RowMapper<Object> mapper = call.getArgument(1);
            var rs = mock(java.sql.ResultSet.class);
            when(rs.getString("user_id")).thenReturn("lawyer-a");
            when(rs.getString("relation_type")).thenReturn(CaseRules.LEAD);
            when(rs.getString("member_name")).thenReturn("主办律师");
            Object lead = mapper.mapRow(rs, 0);
            when(rs.getString("user_id")).thenReturn("assistant-b");
            when(rs.getString("relation_type")).thenReturn(CaseRules.ASSIST);
            when(rs.getString("member_name")).thenReturn("律师助理");
            return List.of(lead, mapper.mapRow(rs, 1));
        }).when(jdbc).query(anyString(), any(RowMapper.class), any(), any());
        var previous = List.of(
                allocation("previous-lead", "lawyer-a", CaseRules.LEAD, "agreed", "50.00"),
                allocation("previous-assistant", "assistant-b", CaseRules.ASSIST, "rejected", "50.00"));
        when(allocationMapper.selectList(any())).thenReturn(previous);
        when(records.update(isNull(), any())).thenReturn(1);
        when(receipts.selected(invoice)).thenReturn(List.of());
        return previous;
    }

    private static CaseInvoiceRequest.ResubmitAllocation resubmitRequest(long revision) {
        return new CaseInvoiceRequest.ResubmitAllocation("invoice-a", revision, "ratio", List.of(
                new CaseInvoiceRequest.Allocation("lawyer-a", new BigDecimal("60"), null),
                new CaseInvoiceRequest.Allocation("assistant-b", new BigDecimal("40"), null)));
    }

    private static CaseInvoice returnedInvoice() {
        var invoice = invoice();
        invoice.setInvoiceStatus("rejected");
        invoice.setInvoiceAmount(new BigDecimal("100.00"));
        invoice.setRevision(1L);
        return invoice;
    }

    private static CaseInvoiceAllocation allocation(String id, String userId, String subjectType,
            String consentStatus, String amount) {
        var allocation = new CaseInvoiceAllocation();
        allocation.setId(id);
        allocation.setTenantId("tenant-a");
        allocation.setCaseId("case-a");
        allocation.setInvoiceId("invoice-a");
        allocation.setSubjectId(userId);
        allocation.setSubjectType(subjectType);
        allocation.setConsentStatus(consentStatus);
        allocation.setAllocationAmount(new BigDecimal(amount));
        allocation.setPayableTotal(new BigDecimal(amount));
        return allocation;
    }

    private static CaseInvoice invoice() {
        var row=new CaseInvoice();row.setId("invoice-a");row.setCaseId("case-a");row.setTenantId("tenant-a");
        row.setInvoiceStatus("pending");row.setRevision(0L);return row;
    }

    private static CaseRecord caseRecord() {
        var row=new CaseRecord();row.setId("case-a");row.setTenantId("tenant-a");
        row.setCaseStatus(CaseRules.CONTRACT_EFFECTIVE);row.setRevision(4L);return row;
    }
}
