package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseBusinessAction;
import com.lawoffice.casefile.entity.CaseLetter;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseBusinessActionMapper;
import com.lawoffice.casefile.mapper.CaseLetterMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.req.CaseLetterRequest;
import com.lawoffice.casefile.service.*;
import com.lawoffice.casefile.service.impl.CaseLetterServiceImpl;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.entity.Tenant;
import com.lawoffice.system.entity.User;
import com.lawoffice.system.mapper.TenantMapper;
import com.lawoffice.system.service.IUserService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 真实提交边界：同批版本、条件字段、隐藏字段清理与公共地址簿。 */
class CaseLetterServiceTest {
    private final RequestContext context=RequestContext.builder().tenantId("tenant-a").userId("user-a").username("user-a").build();
    private final ICaseAccessService access=mock(ICaseAccessService.class);
    private final ICaseReviewAccessService review=mock(ICaseReviewAccessService.class);
    private final ICaseApplicationNotificationService notifications=mock(ICaseApplicationNotificationService.class);
    private final IUserService users=mock(IUserService.class);
    private final CaseLetterMapper letters=mock(CaseLetterMapper.class);
    private final CaseRecordMapper records=mock(CaseRecordMapper.class);
    private final CaseBusinessActionMapper actions=mock(CaseBusinessActionMapper.class);
    private final ICaseUserAddressService addresses=mock(ICaseUserAddressService.class);
    private final ICaseRelations relations=mock(ICaseRelations.class);
    private final TenantMapper tenants=mock(TenantMapper.class);
    private final CaseLetterServiceImpl service=new CaseLetterServiceImpl(access,review,notifications,users,letters,records,actions,addresses,relations,tenants);
    private final CaseRecord row=new CaseRecord();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        var metadata=new MapperBuilderAssistant(new MybatisConfiguration(),"case-letter-test");
        for (Class<?> entity:List.of(CaseRecord.class,CaseLetter.class,CaseBusinessAction.class)) TableInfoHelper.initTableInfo(metadata,entity);
        row.setId("case-a");row.setTenantId("tenant-a");row.setCaseStatus(CaseRules.CLOSING);row.setRevision(7L);row.setCauseNameSnapshot("诈骗罪");
        when(access.require(eq(row.getId()),eq(context),anyBoolean(),any())).thenReturn(row);
        when(records.update(isNull(),any(Wrapper.class))).thenReturn(1);
        var permission=new Permission();permission.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant(context.getUserId())).thenReturn(List.of(permission));
        when(review.operatorName(context)).thenReturn("申请人");
    }

    @Test
    void mixedBatchUsesOneCaseVersionAndPersistsOnlyApplicableContentAndDelivery() {
        var meeting=meetingContent();meeting.setClientName("切换类型前的委托人");meeting.setAgencyAuthority("不适用权限");
        var custom=new CaseLetterRequest.Content();custom.setCustomContent(" 自定义函件内容 ");custom.setDefendantName("不适用当事人");
        var express=new CaseLetterRequest.Item("会见函","不允许覆盖模板名称",meeting,2,"express","不应保留自取地址",
                "收件人","13800138000","广东省珠海市香洲区测试地址",null);

        var result=service.applyBatch(batch(express,pickup("其他","自定义名称",custom)),context);

        assertEquals(2,result.size());assertNotEquals(result.get(0).getId(),result.get(1).getId());
        assertEquals("会见函",result.get(0).getLetterTitle());assertEquals("自定义名称",result.get(1).getLetterTitle());
        assertEquals(8L,row.getRevision());verify(access).require("case-a",context,true,7L);
        verify(records).update(isNull(),any(Wrapper.class));
        var persisted=ArgumentCaptor.forClass(CaseLetter.class);verify(letters,times(2)).insert(persisted.capture());
        var first=persisted.getAllValues().get(0);var second=persisted.getAllValues().get(1);
        assertNull(first.getClientName());assertNull(first.getAgencyAuthority());assertNull(first.getPickupLocation());
        assertEquals("看守所",first.getRecipientName());assertEquals("13800138000",first.getDeliveryRecipientPhone());
        assertEquals("自定义函件内容",second.getCustomContent());assertNull(second.getDefendantName());
        assertEquals("前台",second.getPickupLocation());assertNull(second.getDeliveryRecipientPhone());
        for (CaseLetter letter:persisted.getAllValues()) {
            assertEquals(CaseApplicationRules.PENDING,letter.getLetterStatus());assertEquals(0L,letter.getRevision());
            assertEquals(context.getUserId(),letter.getApplicantUserId());
            verify(notifications).send(row,CaseApplicationRules.LETTER_BIZ_TYPE,letter.getId(),"函件申请",context);
        }
    }

    @Test
    void invalidSecondLetterRejectsWholeBatchBeforeAnyWrite() {
        var invalid=meetingContent();invalid.setDefendantName(" ");
        var error=assertThrows(IllegalArgumentException.class,() -> service.applyBatch(batch(
                pickup("会见函",null,meetingContent()),pickup("会见函",null,invalid)),context));
        assertTrue(error.getMessage().contains("被告人"));
        verifyNoInteractions(letters,actions,notifications);verify(records,never()).update(isNull(),any(Wrapper.class));
        assertEquals(7L,row.getRevision());
    }

    @Test
    void customTypeRequiresNameAndContent() {
        var content=new CaseLetterRequest.Content();content.setCustomContent("内容");
        assertThrows(IllegalArgumentException.class,() -> service.applyBatch(batch(pickup("其他"," ",content)),context));
        content.setCustomContent(" ");
        assertThrows(IllegalArgumentException.class,() -> service.applyBatch(batch(pickup("其他","函件名",content)),context));
        verifyNoInteractions(letters,actions,notifications);
    }

    @Test
    void deliveryRequiresManualPickupOrCompleteExpressContact() {
        var missingPickup=new CaseLetterRequest.Item("会见函",null,meetingContent(),1,"pickup"," ",null,null,null,null);
        var missingPhone=new CaseLetterRequest.Item("会见函",null,meetingContent(),1,"express",null,"收件人",null,"收件地址",null);
        var invalidPhone=new CaseLetterRequest.Item("会见函",null,meetingContent(),1,"express",null,"收件人","abc","收件地址",null);
        assertThrows(IllegalArgumentException.class,() -> service.applyBatch(batch(missingPickup),context));
        assertThrows(IllegalArgumentException.class,() -> service.applyBatch(batch(missingPhone),context));
        assertThrows(IllegalArgumentException.class,() -> service.applyBatch(batch(invalidPhone),context));
        verifyNoInteractions(letters,actions,notifications);
    }

    @Test
    void introductionRejectsExpiredValidityAndNonPositivePeopleCount() {
        var content=new CaseLetterRequest.Content();content.setRecipientOrganization("法院");content.setLawyerName("律师");
        content.setPeopleCount("1");content.setSpecificMatter("事项");content.setIssueDate(LocalDate.of(2026,12,5));
        content.setValidUntil(LocalDate.of(2026,12,4));
        assertThrows(IllegalArgumentException.class,() -> service.applyBatch(batch(pickup("律所介绍信",null,content)),context));
        content.setValidUntil(LocalDate.of(2026,12,6));content.setPeopleCount("0");
        assertThrows(IllegalArgumentException.class,() -> service.applyBatch(batch(pickup("律所介绍信",null,content)),context));
        verifyNoInteractions(letters,actions,notifications);
    }

    @Test
    void courtAndCivilRepresentationUseDifferentPartyFields() {
        var court=meetingContent();court.setClientName("委托人");court.setPartyName("不应保存");
        var civil=meetingContent();civil.setClientName("委托人");civil.setPartyName("当事人");
        var result=service.applyBatch(batch(pickup("律师事务所函(法院)",null,court),
                pickup("律师事务所函(刑附民-诉讼代理人)",null,civil)),context);
        assertEquals("嫌疑人",result.get(0).getContent().getDefendantName());assertNull(result.get(0).getContent().getPartyName());
        assertEquals("当事人",result.get(1).getContent().getPartyName());assertNull(result.get(1).getContent().getDefendantName());
    }

    @Test
    void optionsPrefillCurrentCaseAndShareCurrentUsersAddressBook() {
        var tenant=new Tenant();tenant.setName("测试律师事务所");when(tenants.selectById("tenant-a")).thenReturn(tenant);
        when(relations.read(row)).thenReturn(Map.of("members",List.of(Map.of("relationType","lead_lawyer","userName","主办律师","userId","lawyer-a")),
                "parties",List.of(Map.of("relationType","entrusting","partyName","委托人"),Map.of("relationType","criminal_suspect","partyName","嫌疑人"))));
        var user=new User();user.setPhone("13800138000");when(users.getById("lawyer-a")).thenReturn(user);
        var address=new CaseInvoiceAddressVO();address.setId("address-a");when(addresses.listForCurrentUser(context)).thenReturn(List.of(address));

        var options=service.options("case-a",context);

        assertTrue(options.isCanApply());assertEquals("address-a",options.getAddresses().get(0).getId());
        assertEquals("测试律师事务所",options.getDefaults().getLawFirmName());assertEquals("诈骗罪",options.getDefaults().getCause());
        assertEquals("委托人",options.getDefaults().getClientName());assertEquals("嫌疑人",options.getDefaults().getDefendantName());
        assertEquals("主办律师",options.getDefaults().getLawyerName());assertEquals("13800138000",options.getDefaults().getLawyerPhone());
        assertEquals(LocalDate.now(),options.getDefaults().getIssueDate());
    }

    private CaseLetterRequest.ApplyBatch batch(CaseLetterRequest.Item... items) {
        return new CaseLetterRequest.ApplyBatch("case-a",7L,List.of(items));
    }

    private CaseLetterRequest.Item pickup(String type,String title,CaseLetterRequest.Content content) {
        return new CaseLetterRequest.Item(type,title,content,1,"pickup"," 前台 ","不应保存","13800138000","不应保存",null);
    }

    private CaseLetterRequest.Content meetingContent() {
        var content=new CaseLetterRequest.Content();content.setRecipientOrganization("看守所");content.setLawyerName("律师");
        content.setCause("诈骗罪");content.setDefendantName("嫌疑人");content.setIssueDate(LocalDate.of(2026,12,5));return content;
    }
}
