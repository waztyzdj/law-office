package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.*;
import com.lawoffice.casefile.mapper.*;
import com.lawoffice.casefile.req.CaseContractApplicationRequest;
import com.lawoffice.casefile.req.CaseLetterRequest;
import com.lawoffice.casefile.service.*;
import com.lawoffice.casefile.service.impl.CaseContractApplicationServiceImpl;
import com.lawoffice.casefile.service.impl.CaseLetterServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.entity.Tenant;
import com.lawoffice.system.mapper.TenantMapper;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.vo.FileUploadVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 申请记录的审核与文件授权边界回归，避免 UI 隐藏按钮成为唯一权限边界。 */
class CaseApplicationReviewServiceTest {
    private final RequestContext context=RequestContext.builder().tenantId("tenant-a").userId("user-a").username("user-a").build();
    private final ICaseAccessService access=mock(ICaseAccessService.class);
    private final ICaseReviewAccessService roles=mock(ICaseReviewAccessService.class);
    private final ICaseApplicationNotificationService notifications=mock(ICaseApplicationNotificationService.class);
    private final IUserService users=mock(IUserService.class);
    private final ICaseUserAddressService addressBook=mock(ICaseUserAddressService.class);
    private final ISysFilesService files=mock(ISysFilesService.class);
    private final TenantMapper tenants=mock(TenantMapper.class);
    private final CaseLetterMapper letters=mock(CaseLetterMapper.class);
    private final CaseContractApplicationMapper applications=mock(CaseContractApplicationMapper.class);
    private final CaseContractMapper contracts=mock(CaseContractMapper.class);
    private final CaseRecordMapper records=mock(CaseRecordMapper.class);
    private final CaseBusinessActionMapper actions=mock(CaseBusinessActionMapper.class);
    private final CaseRecord row=new CaseRecord();
    private final CaseLetterServiceImpl letterService=new CaseLetterServiceImpl(access,roles,notifications,users,letters,records,actions,
            addressBook,mock(ICaseRelations.class),tenants);
    private final CaseContractApplicationServiceImpl contractService=new CaseContractApplicationServiceImpl(access,
            addressBook,roles,notifications,users,files,contracts,applications,records,actions,tenants);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        var metadata=new MapperBuilderAssistant(new MybatisConfiguration(),"case-application-test");
        for (Class<?> entity:List.of(CaseRecord.class,CaseLetter.class,CaseContractApplication.class,CaseContract.class,CaseBusinessAction.class))
            TableInfoHelper.initTableInfo(metadata,entity);
        row.setId("case-a");row.setTenantId("tenant-a");row.setCaseStatus(CaseRules.CLOSING);row.setRevision(4L);
        when(access.require(eq("case-a"),eq(context),anyBoolean(),any())).thenReturn(row);
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);
        when(roles.operatorName(context)).thenReturn("用户甲");
        Permission edit=new Permission();edit.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of(edit));
    }

    @Test
    void nonRiskManagerCannotReviewEitherApplicationKind() {
        assertThrows(IllegalArgumentException.class,() -> contractService.review(new CaseContractApplicationRequest.Review("application-a",0L,"approve",null),context));
        assertThrows(IllegalArgumentException.class,() -> letterService.review(new CaseLetterRequest.Review("letter-a",0L,"approve",null),context));
        verifyNoInteractions(access,applications,letters,notifications);
    }

    @Test
    void pendingContractApplicationDoesNotGrantDownloadPermission() {
        CaseContractApplication application=contractApplication(CaseApplicationRules.PENDING);
        when(applications.selectOne(any())).thenReturn(application);
        assertThrows(IllegalArgumentException.class,() -> contractService.requireDownload(application.getId(),context));
        verifyNoInteractions(access,files);
    }

    @Test
    void submittedClosureDisablesContractApplicationOptions() {
        CaseContract contract=new CaseContract();contract.setId("contract-a");contract.setFileRelationId("relation-a");
        contract.setContractType(CaseRules.CONTRACT_FORMAL);contract.setContractStatus("effective");
        when(contracts.selectList(any())).thenReturn(List.of(contract));
        FileUploadVO file=new FileUploadVO();file.setRelationId("relation-a");file.setFileId("file-a");
        when(files.listFilesByBiz("case","case-a")).thenReturn(List.of(file));
        Tenant tenant=new Tenant();tenant.setName("测试律师事务所");when(tenants.selectById("tenant-a")).thenReturn(tenant);

        for (String status:List.of(CaseRules.CLOSE_RISK_PENDING,CaseRules.CLOSE_REJECTED)) {
            row.setCaseStatus(status);
            var options=contractService.options("case-a",context);
            assertFalse(options.isCanApply());
            assertEquals(1,options.getTemplates().size());
            assertTrue(options.getAddresses().isEmpty());
        }
        verifyNoInteractions(addressBook);
    }

    @Test
    void submittedClosureRejectsContractApplicationAtTheServiceBoundary() {
        var request=new CaseContractApplicationRequest.Apply("case-a",4L,"contract-a",CaseRules.CONTRACT_FORMAL,
                1,null,"pickup",null,null,null);

        for (String status:List.of(CaseRules.CLOSE_RISK_PENDING,CaseRules.CLOSE_REJECTED)) {
            row.setCaseStatus(status);
            assertThrows(IllegalArgumentException.class,() -> contractService.apply(request,context));
        }

        verifyNoInteractions(applications,actions,notifications);
    }

    @Test
    void contractApprovalCompletesSharedTaskOnlyOnce() {
        CaseContractApplication application=contractApplication(CaseApplicationRules.PENDING);
        when(applications.selectOne(any())).thenReturn(application);
        when(roles.isRiskManager(context)).thenReturn(true);
        when(applications.update(eq(application),any())).thenReturn(1);
        CaseContract contract=new CaseContract();contract.setId("contract-a");contract.setFileRelationId("relation-a");
        when(contracts.selectList(any())).thenReturn(List.of(contract));
        FileUploadVO file=new FileUploadVO();file.setRelationId("relation-a");file.setFileId("file-a");
        when(files.listFilesByBiz("case","case-a")).thenReturn(List.of(file));
        var request=new CaseContractApplicationRequest.Review(application.getId(),0L,"approve",null);

        var result=contractService.review(request,context);

        assertEquals(CaseApplicationRules.APPROVED,result.getApplicationStatus());assertEquals(1L,result.getRevision());
        assertEquals(context.getUserId(),result.getReviewerUserId());assertTrue(result.isCanDownload());assertFalse(result.isCanReview());
        assertThrows(IllegalArgumentException.class,() -> contractService.review(request,context));
        verify(notifications).complete(CaseApplicationRules.CONTRACT_BIZ_TYPE,application.getId(),context);
        verify(applications).update(eq(application),any());
    }

    @Test
    void rejectedContractCannotGrantDownloadPermissionAndRequiresAnOpinion() {
        CaseContractApplication application=contractApplication(CaseApplicationRules.PENDING);
        when(applications.selectOne(any())).thenReturn(application);when(roles.isRiskManager(context)).thenReturn(true);
        when(applications.update(eq(application),any())).thenReturn(1);
        assertThrows(IllegalArgumentException.class,() -> contractService.review(new CaseContractApplicationRequest.Review(application.getId(),0L,"reject","  "),context));
        var result=contractService.review(new CaseContractApplicationRequest.Review(application.getId(),0L,"reject","  资料不齐  "),context);
        assertEquals(CaseApplicationRules.REJECTED,result.getApplicationStatus());assertEquals("资料不齐",result.getReviewComment());
        assertFalse(result.isCanDownload());assertFalse(result.isCanReview());
        verifyNoInteractions(files,contracts);
    }

    @Test
    void letterSubmissionCreatesRealPendingRecordAndNotifiesRiskManagers() {
        var request=new CaseLetterRequest.Apply("case-a",4L,"lawyer_letter","律师函","收件方","申请说明");
        var result=letterService.apply(request,context);
        var stored=ArgumentCaptor.forClass(CaseLetter.class);verify(letters).insert(stored.capture());
        assertEquals(CaseApplicationRules.PENDING,result.getLetterStatus());assertEquals(0L,result.getRevision());
        assertEquals("律师函",stored.getValue().getLetterTitle());assertEquals(context.getUserId(),stored.getValue().getApplicantUserId());
        verify(notifications).send(row,CaseApplicationRules.LETTER_BIZ_TYPE,stored.getValue().getId(),"函件申请",context);
        assertEquals(5L,row.getRevision());
    }

    @Test
    void staleLetterReviewAndRepeatedReviewCannotOverwriteTheFirstResult() {
        CaseLetter letter=new CaseLetter();letter.setId("letter-a");letter.setTenantId("tenant-a");letter.setCaseId("case-a");
        letter.setLetterStatus(CaseApplicationRules.PENDING);letter.setRevision(2L);
        when(letters.selectOne(any())).thenReturn(letter);when(roles.isRiskManager(context)).thenReturn(true);
        when(letters.update(eq(letter),any())).thenReturn(1);
        assertThrows(IllegalArgumentException.class,() -> letterService.review(new CaseLetterRequest.Review("letter-a",1L,"approve",null),context));
        var result=letterService.review(new CaseLetterRequest.Review("letter-a",2L,"reject","请补充抬头"),context);
        assertEquals(CaseApplicationRules.REJECTED,result.getLetterStatus());assertEquals(3L,result.getRevision());
        assertThrows(IllegalArgumentException.class,() -> letterService.review(new CaseLetterRequest.Review("letter-a",3L,"approve",null),context));
        verify(notifications).complete(CaseApplicationRules.LETTER_BIZ_TYPE,"letter-a",context);verify(letters).update(eq(letter),any());
    }

    private CaseContractApplication contractApplication(String status) {
        CaseContractApplication application=new CaseContractApplication();application.setId("application-a");application.setCaseId("case-a");
        application.setTenantId("tenant-a");application.setContractId("contract-a");application.setApplicationStatus(status);
        application.setApplicantUserId(context.getUserId());application.setRevision(0L);return application;
    }
}
