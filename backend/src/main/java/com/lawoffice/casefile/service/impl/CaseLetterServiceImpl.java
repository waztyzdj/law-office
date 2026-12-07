package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.constant.CaseLetterRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseBusinessAction;
import com.lawoffice.casefile.entity.CaseLetter;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseBusinessActionMapper;
import com.lawoffice.casefile.mapper.CaseLetterMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.req.CaseLetterRequest;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseApplicationNotificationService;
import com.lawoffice.casefile.service.ICaseLetterService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.ICaseUserAddressService;
import com.lawoffice.casefile.service.ICaseRelations;
import com.lawoffice.casefile.vo.CaseLetterVO;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.mapper.TenantMapper;
import com.lawoffice.util.EntityFillUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 函件申请作为独立业务记录审核，不通过通用生命周期动作虚构申请成功。 */
@Service
@RequiredArgsConstructor
public class CaseLetterServiceImpl implements ICaseLetterService {
    private final ICaseAccessService access;
    private final ICaseReviewAccessService reviewAccess;
    private final ICaseApplicationNotificationService notifications;
    private final IUserService users;
    private final CaseLetterMapper letters;
    private final CaseRecordMapper records;
    private final CaseBusinessActionMapper actions;
    private final ICaseUserAddressService addressBook;
    private final ICaseRelations relations;
    private final TenantMapper tenants;

    @Override
    @Transactional(readOnly=true)
    public CaseLetterVO.Options options(String caseId,RequestContext context) {
        CaseRecord row=access.require(caseId,context,false,null);
        var result=new CaseLetterVO.Options();result.setCaseId(row.getId());result.setCaseTitle(row.getCaseTitle());
        result.setRevision(row.getRevision());result.setCanApply(canApply(row,context));
        result.setDefaults(contentDefaults(row,context));
        result.setAddresses(result.isCanApply() ? addressBook.listForCurrentUser(context) : List.of());return result;
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseInvoiceAddressVO saveAddress(CaseInvoiceAddressRequest request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,false,null);
        requireCanApply(row,context);
        return addressBook.saveForCurrentUser(request,context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public List<CaseLetterVO> applyBatch(CaseLetterRequest.ApplyBatch request,RequestContext context) {
        if (request==null || !StringUtils.hasText(request.caseId()) || request.revision()==null || request.revision()<0
                || request.letters()==null || request.letters().isEmpty() || request.letters().size()>50)
            throw new IllegalArgumentException("请选择案件并添加1-50封函件");
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        requireCanApply(row,context);
        // 所有函件先校验再写入，后续任一写入或通知失败仍由同一事务全量回滚。
        List<CaseLetter> prepared=request.letters().stream().map(this::prepareLetter).toList();
        for (CaseLetter letter:prepared) {
            initializeLetter(letter,row,context);
            letters.insert(letter);
            saveAction(row,letter,context,"submitted",letter.getRemark());
            notifications.send(row,CaseApplicationRules.LETTER_BIZ_TYPE,letter.getId(),"函件申请",context);
        }
        updateCaseRevision(row,context);
        return prepared.stream().map(letter -> toVO(letter,row,false)).toList();
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseLetterVO apply(CaseLetterRequest.Apply request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        requireCanApply(row,context);
        String type=trim(request.letterType()),title=trim(request.letterTitle());
        if (type==null || type.length()>32 || title==null || title.length()>200)
            throw new IllegalArgumentException("请填写有效函件类型和函件标题");
        String recipient=trim(request.recipientName()),remark=trim(request.remark());
        if ((recipient!=null && recipient.length()>200) || (remark!=null && remark.length()>1000))
            throw new IllegalArgumentException("收件方或申请备注超出长度限制");
        var letter=new CaseLetter();
        letter.setLetterType(type);letter.setLetterTitle(title);letter.setRecipientName(recipient);letter.setRemark(remark);
        initializeLetter(letter,row,context);letters.insert(letter);
        saveAction(row,letter,context,"submitted",remark);
        notifications.send(row,CaseApplicationRules.LETTER_BIZ_TYPE,letter.getId(),"函件申请",context);
        updateCaseRevision(row,context);
        return toVO(letter,row,false);
    }

    @Override
    @Transactional(readOnly=true)
    public List<CaseLetterVO> list(String caseId,RequestContext context) {
        CaseRecord row=access.require(caseId,context,false,null);
        boolean reviewer=reviewAccess.isRiskManager(context);
        return letters.selectList(new LambdaQueryWrapper<CaseLetter>().eq(CaseLetter::getTenantId,context.getTenantId())
                .eq(CaseLetter::getCaseId,row.getId()).eq(CaseLetter::getDeleteFlag,0)
                .orderByDesc(CaseLetter::getAppliedAt).orderByDesc(CaseLetter::getId))
                .stream().map(letter -> toVO(letter,row,reviewer)).toList();
    }

    @Override
    @Transactional(readOnly=true)
    public CaseLetterVO detail(String id,RequestContext context) {
        CaseLetter letter=requireLetter(id,context);
        CaseRecord row=access.require(letter.getCaseId(),context,false,null);
        return toVO(letter,row,reviewAccess.isRiskManager(context));
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseLetterVO review(CaseLetterRequest.Review request,RequestContext context) {
        if (!reviewAccess.isRiskManager(context)) throw new IllegalArgumentException("仅当前租户风控主管可审核函件申请");
        CaseLetter initial=requireLetter(request.id(),context);
        CaseRecord row=access.require(initial.getCaseId(),context,true,null);
        // 同案申请与审核统一锁案件，重读后再校验申请版本，首位审核人结束共享待办。
        CaseLetter letter=requireLetter(request.id(),context);
        if (!CaseApplicationRules.PENDING.equals(letter.getLetterStatus())) throw new IllegalArgumentException("函件申请已处理，请刷新后查看结果");
        if (!Objects.equals(letter.getRevision(),request.revision())) throw new IllegalArgumentException("函件申请已更新，请刷新后重试");
        if (CaseRules.CANCELED.equals(row.getCaseStatus())) throw new IllegalArgumentException("案件已作废，不能审核函件申请");
        boolean approved=CaseRules.REVIEW_APPROVE.equals(request.result());
        if (!approved && !CaseRules.REVIEW_REJECT.equals(request.result())) throw new IllegalArgumentException("请选择有效审核结果");
        String comment=trim(request.comment());
        if (!approved && comment==null) throw new IllegalArgumentException("退回时请填写审核意见");
        if (comment!=null && comment.length()>2000) throw new IllegalArgumentException("审核意见最多2000字");
        letter.setLetterStatus(approved ? CaseApplicationRules.APPROVED : CaseApplicationRules.REJECTED);
        letter.setRevision(request.revision()+1);letter.setReviewerUserId(context.getUserId());letter.setReviewerName(reviewAccess.operatorName(context));
        letter.setReviewedAt(LocalDateTime.now());letter.setReviewComment(comment==null ? "同意" : comment);
        EntityFillUtils.fillAuditFields(letter,context,false);
        int updated=letters.update(letter,new LambdaUpdateWrapper<CaseLetter>().eq(CaseLetter::getId,letter.getId())
                .eq(CaseLetter::getTenantId,context.getTenantId()).eq(CaseLetter::getDeleteFlag,0)
                .eq(CaseLetter::getRevision,request.revision()).eq(CaseLetter::getLetterStatus,CaseApplicationRules.PENDING));
        if (updated!=1) throw new IllegalArgumentException("函件申请已处理，请刷新后查看结果");
        notifications.complete(CaseApplicationRules.LETTER_BIZ_TYPE,letter.getId(),context);
        saveAction(row,letter,context,letter.getLetterStatus(),letter.getReviewComment());
        updateCaseRevision(row,context);
        return toVO(letter,row,true);
    }

    /** 当前租户和软删除边界必须在按ID定位时显式校验，不能信任待办或消息传入的ID。 */
    private CaseLetter requireLetter(String id,RequestContext context) {
        CaseLetter letter=letters.selectOne(new LambdaQueryWrapper<CaseLetter>().eq(CaseLetter::getId,id)
                .eq(CaseLetter::getTenantId,context.getTenantId()).eq(CaseLetter::getDeleteFlag,0));
        if (letter==null) throw new IllegalArgumentException("函件申请不存在或无权访问");return letter;
    }

    /** 查询选项仅返回能力，非办理角色仍可正常打开案件及查看申请结果。 */
    private boolean canApply(CaseRecord row,RequestContext context) {
        try { requireCanApply(row,context);return true; }
        catch (RuntimeException denied) { return false; }
    }

    /** 申请要求案件编辑权限及办理范围，且已完成成案审核。 */
    private void requireCanApply(CaseRecord row,RequestContext context) {
        if (!CaseLetterRules.APPLY_STATUSES.contains(row.getCaseStatus())) throw new IllegalArgumentException("当前案件状态不能申请函件");
        if (users.getUserPermissionsInCurrentTenant(context.getUserId()).stream().noneMatch(permission -> CaseRules.EDIT.equals(permission.getPerms())))
            throw new IllegalArgumentException("缺少案件编辑权限");
        try { access.requireHandler(row,context); }
        catch (RuntimeException denied) { access.requireAdministrator(context); }
    }

    /** 每次申请和审核都追加案件日志，避免同案多份函件申请覆盖历史。 */
    private void saveAction(CaseRecord row,CaseLetter letter,RequestContext context,String status,String remark) {
        var action=new CaseBusinessAction();action.setId(IdWorker.getIdStr());action.setTenantId(row.getTenantId());action.setCaseId(row.getId());
        action.setStageCode(CaseRules.STAGE_CONTRACT);action.setActionCode(CaseRules.ACTION_LETTER_APPLY);action.setActionStatus(status);
        action.setRelatedType(CaseLetterRules.RELATED_TYPE);action.setRelatedId(letter.getId());action.setOperatorUserId(context.getUserId());
        action.setOperatorName(reviewAccess.operatorName(context));action.setOperatedAt(LocalDateTime.now());action.setRemark(trim(remark));
        EntityFillUtils.fillAuditFields(action,context,true);actions.insert(action);
    }

    /** 递增已锁定案件的版本，阻止重复提交及旧详情继续覆盖其他操作。 */
    private void updateCaseRevision(CaseRecord row,RequestContext context) {
        long previous=row.getRevision();
        int updated=records.update(null,new LambdaUpdateWrapper<CaseRecord>().eq(CaseRecord::getId,row.getId())
                .eq(CaseRecord::getTenantId,context.getTenantId()).eq(CaseRecord::getDeleteFlag,0).eq(CaseRecord::getRevision,previous)
                .set(CaseRecord::getRevision,previous+1).set(CaseRecord::getUpdateBy,context.getUsername()).set(CaseRecord::getUpdateTime,LocalDateTime.now()));
        if (updated!=1) throw new IllegalArgumentException("案件已更新，请刷新后重试");row.setRevision(previous+1);
    }

    private CaseLetterVO toVO(CaseLetter letter,CaseRecord row,boolean reviewer) {
        var result=new CaseLetterVO();result.setId(letter.getId());result.setCaseId(row.getId());result.setCaseTitle(row.getCaseTitle());
        result.setLetterType(letter.getLetterType());result.setLetterTitle(letter.getLetterTitle());result.setRecipientName(letter.getRecipientName());
        var content=new CaseLetterRequest.Content();BeanUtils.copyProperties(letter,content);result.setContent(content);
        result.setCopies(letter.getCopies());result.setDeliveryMethod(letter.getDeliveryMethod());result.setPickupLocation(letter.getPickupLocation());
        result.setDeliveryRecipientName(letter.getDeliveryRecipientName());result.setDeliveryRecipientPhone(letter.getDeliveryRecipientPhone());
        result.setDeliveryRecipientAddress(letter.getDeliveryRecipientAddress());
        result.setLetterStatus(letter.getLetterStatus());result.setApplicantUserId(letter.getApplicantUserId());result.setApplicantName(letter.getApplicantName());
        result.setAppliedAt(letter.getAppliedAt());result.setCompletedAt(letter.getCompletedAt());result.setFileRelationId(letter.getFileRelationId());
        result.setRemark(letter.getRemark());result.setRevision(letter.getRevision());result.setReviewerUserId(letter.getReviewerUserId());
        result.setReviewerName(letter.getReviewerName());result.setReviewedAt(letter.getReviewedAt());result.setReviewComment(letter.getReviewComment());
        result.setCanReview(reviewer && !CaseRules.CANCELED.equals(row.getCaseStatus())
                && !CaseRules.isReadOnlyCaseStatus(row.getCaseStatus())
                && CaseApplicationRules.PENDING.equals(letter.getLetterStatus()));return result;
    }

    /** 同批中每封仍拥有独立主键、申请版本和审核快照。 */
    private void initializeLetter(CaseLetter letter,CaseRecord row,RequestContext context) {
        letter.setId(IdWorker.getIdStr());letter.setTenantId(row.getTenantId());letter.setCaseId(row.getId());
        letter.setLetterStatus(CaseApplicationRules.PENDING);letter.setRevision(0L);
        letter.setApplicantUserId(context.getUserId());letter.setApplicantName(reviewAccess.operatorName(context));letter.setAppliedAt(LocalDateTime.now());
        EntityFillUtils.fillAuditFields(letter,context,true);
    }

    /** 已知模板名称固定，未知字典项和其他类型要求手填名称；不持久化不适用的隐藏字段。 */
    private CaseLetter prepareLetter(CaseLetterRequest.Item input) {
        if (input==null) throw new IllegalArgumentException("函件不能为空");
        String type=limited(input.letterType(),32,"函件类型",true);
        boolean known=CaseLetterRules.CONTENT_FIELDS.containsKey(type);
        String title=known ? type : limited(input.letterTitle(),200,"函件名称",true);
        var content=normalizeContent(type,input.content());
        var letter=new CaseLetter();BeanUtils.copyProperties(content,letter);
        letter.setLetterType(type);letter.setLetterTitle(title);letter.setRecipientName(content.getRecipientOrganization());
        if (input.copies()==null || input.copies()<1 || input.copies()>9999) throw new IllegalArgumentException("函件份数须为1-9999的整数");
        letter.setCopies(input.copies());letter.setRemark(limited(input.remark(),1000,"备注",false));
        if (input.deliveryMethod()==null || !CaseLetterRules.DELIVERY_METHODS.contains(input.deliveryMethod())) throw new IllegalArgumentException("请选择取件方式");
        letter.setDeliveryMethod(input.deliveryMethod());
        if (CaseLetterRules.PICKUP.equals(input.deliveryMethod())) {
            letter.setPickupLocation(limited(input.pickupLocation(),500,"取件地点",true));
        } else {
            letter.setDeliveryRecipientName(limited(input.deliveryRecipientName(),100,"快递收件人",true));
            String phone=limited(input.deliveryRecipientPhone(),30,"快递联系电话",true);
            if (!phone.matches("1\\d{10}")) throw new IllegalArgumentException("请填写有效的收件人手机号");
            letter.setDeliveryRecipientPhone(phone);
            letter.setDeliveryRecipientAddress(limited(input.deliveryRecipientAddress(),500,"收件地址",true));
        }
        return letter;
    }

    /** 以服务端模板字段白名单约束内容，客户端切换类型后残留字段不会进入公共表。 */
    private CaseLetterRequest.Content normalizeContent(String type,CaseLetterRequest.Content input) {
        if (input==null) throw new IllegalArgumentException("请添加函件内容");
        List<String> required=CaseLetterRules.CONTENT_FIELDS.getOrDefault(type,List.of("customContent"));
        List<String> applicable=new ArrayList<>(required);
        if (CaseLetterRules.PHONE_TYPES.contains(type)) applicable.add("lawyerPhone");
        var result=new CaseLetterRequest.Content();
        BeanWrapper source=new BeanWrapperImpl(input),target=new BeanWrapperImpl(result);
        for (String field:applicable) {
            Object value=source.getPropertyValue(field);
            if ("issueDate".equals(field) || "validUntil".equals(field)) {
                if (value==null) throw new IllegalArgumentException("请填写"+CaseLetterRules.CONTENT_LABELS.get(field));
                LocalDate date=(LocalDate)value;
                if (date.getYear()<1000 || date.getYear()>9999) throw new IllegalArgumentException("请填写有效的"+CaseLetterRules.CONTENT_LABELS.get(field));
                target.setPropertyValue(field,value);
            } else {
                target.setPropertyValue(field,limited((String)value,CaseLetterRules.CONTENT_LENGTHS.get(field),
                        CaseLetterRules.CONTENT_LABELS.get(field),required.contains(field)));
            }
        }
        if (result.getCaseStage()!=null && !CaseLetterRules.CASE_STAGES.contains(result.getCaseStage()))
            throw new IllegalArgumentException("请选择有效案件阶段");
        if (result.getPeopleCount()!=null && !result.getPeopleCount().matches("[1-9]\\d{0,9}"))
            throw new IllegalArgumentException("人数须为正整数");
        if (result.getValidUntil()!=null && result.getIssueDate()!=null && result.getValidUntil().isBefore(result.getIssueDate()))
            throw new IllegalArgumentException("有效期不能早于出函日期");
        return result;
    }

    /** 默认快照只来自当前可见案件和本租户资料，字段仍允许申请人确认或修改。 */
    @SuppressWarnings("unchecked")
    private CaseLetterRequest.Content contentDefaults(CaseRecord row,RequestContext context) {
        var result=new CaseLetterRequest.Content();result.setCause(row.getCauseNameSnapshot());result.setIssueDate(LocalDate.now());
        var tenant=tenants.selectById(context.getTenantId());
        if (tenant!=null) result.setLawFirmName(tenant.getName());
        Map<String,Object> linked=relations.read(row);
        var members=(List<Map<String,Object>>)linked.getOrDefault("members",List.of());
        var parties=(List<Map<String,Object>>)linked.getOrDefault("parties",List.of());
        result.setClientName(joinNames(parties,Set.of("entrusting"),"partyName"));
        result.setPartyName(result.getClientName());result.setAppellant(result.getClientName());
        String defendants=joinNames(parties,Set.of("criminal_suspect"),"partyName");
        if (defendants==null) defendants=joinNames(parties,Set.of("relative_opponent"),"partyName");
        result.setDefendantName(defendants);
        List<Map<String,Object>> lawyers=members.stream().filter(member -> CaseRules.LEAD.equals(member.get("relationType"))).toList();
        if (lawyers.isEmpty()) lawyers=members.stream().filter(member -> CaseRules.CO.equals(member.get("relationType"))).toList();
        result.setLawyerName(joinNames(lawyers,CaseRules.LAWYERS,"userName"));
        if (!lawyers.isEmpty() && lawyers.get(0).get("userId")!=null) {
            var user=users.getById(lawyers.get(0).get("userId").toString());
            if (user!=null) result.setLawyerPhone(user.getPhone());
        }
        return result;
    }

    /** 多方名称保留已有业务排序，并以中文顿号组成可编辑的快照。 */
    private String joinNames(List<Map<String,Object>> values,Set<String> roles,String field) {
        String names=values.stream().filter(value -> roles.contains(value.get("relationType")))
                .map(value -> value.get(field)).filter(Objects::nonNull).map(Object::toString)
                .filter(StringUtils::hasText).distinct().collect(Collectors.joining("、"));
        return trim(names);
    }

    /** 服务层也执行长度和条件必填校验，避免非HTTP调用绕过校验。 */
    private String limited(String value,int max,String label,boolean required) {
        String normalized=trim(value);
        if (normalized==null && required) throw new IllegalArgumentException("请填写"+label);
        if (normalized!=null && normalized.length()>max) throw new IllegalArgumentException(label+"最多"+max+"字");
        return normalized;
    }

    private String trim(String value) { return StringUtils.hasText(value) ? value.trim() : null; }
}
