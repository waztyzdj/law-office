package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.constant.CaseContractApplicationRules;
import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.*;
import com.lawoffice.casefile.mapper.*;
import com.lawoffice.casefile.req.CaseContractApplicationRequest;
import com.lawoffice.casefile.service.*;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.casefile.vo.CaseContractApplicationVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.mapper.TenantMapper;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.vo.FileUploadVO;
import com.lawoffice.util.EntityFillUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.*;

/** 从已审核正式文件申请获取；风控审核申请后才授予申请人文件读取能力。 */
@Service
@RequiredArgsConstructor
public class CaseContractApplicationServiceImpl implements ICaseContractApplicationService {
    private final ICaseAccessService access;
    private final ICaseUserAddressService addressBook;
    private final ICaseReviewAccessService reviewers;
    private final ICaseApplicationNotificationService notifications;
    private final IUserService users;
    private final ISysFilesService files;
    private final CaseContractMapper contracts;
    private final CaseContractApplicationMapper applications;
    private final CaseRecordMapper records;
    private final CaseBusinessActionMapper actions;
    private final TenantMapper tenants;

    @Override
    @Transactional(readOnly=true)
    public CaseContractApplicationVO.Options options(String caseId,RequestContext context) {
        CaseRecord row=access.require(caseId,context,false,null);
        Map<String,FileUploadVO> fileMap=filesByRelation(caseId);
        List<CaseContract> approved=approvedContracts(row).stream()
                .filter(contract -> fileMap.containsKey(contract.getFileRelationId())).toList();
        Map<String,CaseContract> byId=new HashMap<>();approved.forEach(contract -> byId.put(contract.getId(),contract));
        var result=new CaseContractApplicationVO.Options();result.setCaseId(row.getId());result.setCaseTitle(row.getCaseTitle());
        result.setRevision(row.getRevision());result.setPickupLocation(pickupLocation(context));
        result.setTemplates(approved.stream().map(contract -> new CaseContractApplicationVO.Template(
                contract.getId(),contract.getContractName(),CaseRules.CONTRACT_FORMAL)).toList());
        result.setCanApply(!approved.isEmpty() && canApply(row,context));
        result.setAddresses(result.isCanApply() ? addressBook.listForCurrentUser(context) : List.of());
        boolean reviewer=reviewers.isRiskManager(context);
        result.setApplications(applications.selectList(new LambdaQueryWrapper<CaseContractApplication>()
                .eq(CaseContractApplication::getTenantId,context.getTenantId()).eq(CaseContractApplication::getCaseId,caseId)
                .eq(CaseContractApplication::getApplicantUserId,context.getUserId()).eq(CaseContractApplication::getDeleteFlag,0)
                .orderByDesc(CaseContractApplication::getAppliedAt)).stream().map(application -> {
                    var item=toVO(application,row,context,reviewer);
                    item.setCanDownload(item.isCanDownload() && byId.containsKey(application.getContractId()));
                    return item;
                }).toList());
        return result;
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseInvoiceAddressVO saveAddress(CaseInvoiceAddressRequest request, RequestContext context) {
        CaseRecord row = access.require(request.caseId(), context, false, null);
        if (!canApply(row, context)) throw new IllegalArgumentException("仅有案件编辑权限的本案办理人或管理员可维护收件地址");
        return addressBook.saveForCurrentUser(request, context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseContractApplicationVO apply(CaseContractApplicationRequest.Apply request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        if (!canApply(row,context)) throw new IllegalArgumentException("仅有案件编辑权限的本案办理人或管理员可申请合同");
        validate(request);
        CaseContract contract=requireApprovedContract(row,request.contractId());
        if (!filesByRelation(row.getId()).containsKey(contract.getFileRelationId()))
            throw new IllegalArgumentException("合同文件已失效，请刷新后重试");
        var application=new CaseContractApplication();application.setId(IdWorker.getIdStr());
        application.setTenantId(context.getTenantId());application.setCaseId(row.getId());application.setContractId(contract.getId());
        application.setContractType(CaseRules.CONTRACT_FORMAL);application.setTemplateName(contract.getContractName());
        application.setCopies(request.copies());application.setRemark(trim(request.remark()));application.setDeliveryMethod(request.deliveryMethod());
        if (CaseContractApplicationRules.PICKUP.equals(request.deliveryMethod())) {
            application.setPickupLocation(pickupLocation(context));
        } else {
            application.setRecipientName(trim(request.recipientName()));application.setRecipientPhone(trim(request.recipientPhone()));
            application.setRecipientAddress(trim(request.recipientAddress()));
        }
        application.setApplicantUserId(context.getUserId());application.setApplicantName(reviewers.operatorName(context));
        application.setApplicationStatus(CaseApplicationRules.PENDING);application.setRevision(0L);
        application.setAppliedAt(LocalDateTime.now());EntityFillUtils.fillAuditFields(application,context,true);applications.insert(application);
        var action=new CaseBusinessAction();action.setId(IdWorker.getIdStr());action.setTenantId(context.getTenantId());
        action.setCaseId(row.getId());action.setStageCode(CaseRules.STAGE_CONTRACT);action.setActionCode(CaseRules.ACTION_CONTRACT_APPLY);
        action.setActionStatus("submitted");action.setRelatedType(CaseContractApplicationRules.RELATED_TYPE);action.setRelatedId(application.getId());
        action.setOperatorUserId(context.getUserId());action.setOperatorName(application.getApplicantName());action.setOperatedAt(application.getAppliedAt());
        action.setRemark("申请获取正式合同，份数："+application.getCopies()+"，取件方式："
                +(CaseContractApplicationRules.PICKUP.equals(application.getDeliveryMethod()) ? "自取" : "快递"));
        EntityFillUtils.fillAuditFields(action,context,true);actions.insert(action);
        notifications.send(row,CaseApplicationRules.CONTRACT_BIZ_TYPE,application.getId(),"合同获取申请",context);
        updateCaseRevision(row,context);
        return toVO(application,row,context,reviewers.isRiskManager(context));
    }

    @Override
    @Transactional(readOnly=true)
    public List<CaseContractApplicationVO> list(String caseId,RequestContext context) {
        CaseRecord row=access.require(caseId,context,false,null);
        boolean reviewer=reviewers.isRiskManager(context);
        return applications.selectList(new LambdaQueryWrapper<CaseContractApplication>()
                .eq(CaseContractApplication::getTenantId,context.getTenantId())
                .eq(CaseContractApplication::getCaseId,row.getId()).eq(CaseContractApplication::getDeleteFlag,0)
                .orderByDesc(CaseContractApplication::getAppliedAt).orderByDesc(CaseContractApplication::getId))
                .stream().map(application -> toVO(application,row,context,reviewer)).toList();
    }

    @Override
    @Transactional(readOnly=true)
    public CaseContractApplicationVO detail(String applicationId,RequestContext context) {
        CaseContractApplication application=requireApplication(applicationId,context);
        CaseRecord row=access.require(application.getCaseId(),context,false,null);
        return toVO(application,row,context,reviewers.isRiskManager(context));
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseContractApplicationVO review(CaseContractApplicationRequest.Review request,RequestContext context) {
        if (!reviewers.isRiskManager(context)) throw new IllegalArgumentException("仅当前租户风控主管可审核合同获取申请");
        CaseContractApplication initial=requireApplication(request.id(),context);
        CaseRecord row=access.require(initial.getCaseId(),context,true,null);
        // 先锁案件再重读申请，使多个共享待办审核人不能覆盖首位审核结果。
        CaseContractApplication application=requireApplication(request.id(),context);
        if (!CaseApplicationRules.PENDING.equals(application.getApplicationStatus()))
            throw new IllegalArgumentException("合同获取申请已处理，请刷新后查看结果");
        if (!Objects.equals(application.getRevision(),request.revision()))
            throw new IllegalArgumentException("合同获取申请已更新，请刷新后重试");
        if (CaseRules.CANCELED.equals(row.getCaseStatus())) throw new IllegalArgumentException("案件已作废，不能审核合同获取申请");
        boolean approved=CaseRules.REVIEW_APPROVE.equals(request.result());
        if (!approved && !CaseRules.REVIEW_REJECT.equals(request.result())) throw new IllegalArgumentException("请选择有效审核结果");
        String comment=trim(request.comment());
        if (!approved && comment==null) throw new IllegalArgumentException("退回时请填写审核意见");
        if (comment!=null && comment.length()>2000) throw new IllegalArgumentException("审核意见最多2000字");
        if (approved) {
            CaseContract contract=requireApprovedContract(row,application.getContractId());
            if (!filesByRelation(row.getId()).containsKey(contract.getFileRelationId()))
                throw new IllegalArgumentException("合同文件已失效，不能通过获取申请");
        }
        application.setApplicationStatus(approved ? CaseApplicationRules.APPROVED : CaseApplicationRules.REJECTED);
        application.setReviewerUserId(context.getUserId());application.setReviewerName(reviewers.operatorName(context));
        application.setReviewedAt(LocalDateTime.now());application.setReviewComment(comment==null ? "同意" : comment);
        application.setRevision(request.revision()+1);EntityFillUtils.fillAuditFields(application,context,false);
        int updated=applications.update(application,new LambdaUpdateWrapper<CaseContractApplication>()
                .eq(CaseContractApplication::getId,application.getId()).eq(CaseContractApplication::getTenantId,context.getTenantId())
                .eq(CaseContractApplication::getDeleteFlag,0).eq(CaseContractApplication::getRevision,request.revision())
                .eq(CaseContractApplication::getApplicationStatus,CaseApplicationRules.PENDING));
        if (updated!=1) throw new IllegalArgumentException("合同获取申请已处理，请刷新后查看结果");
        notifications.complete(CaseApplicationRules.CONTRACT_BIZ_TYPE,application.getId(),context);
        saveReviewAction(row,application,context);
        updateCaseRevision(row,context);
        return toVO(application,row,context,true);
    }

    @Override
    @Transactional(readOnly=true)
    public FileUploadVO requireDownload(String applicationId,RequestContext context) {
        CaseContractApplication application=applications.selectOne(new LambdaQueryWrapper<CaseContractApplication>()
                .eq(CaseContractApplication::getId,applicationId).eq(CaseContractApplication::getTenantId,context.getTenantId())
                .eq(CaseContractApplication::getApplicantUserId,context.getUserId()).eq(CaseContractApplication::getDeleteFlag,0));
        if (application==null) throw new IllegalArgumentException("合同申请不存在或不属于当前用户");
        if (!CaseApplicationRules.APPROVED.equals(application.getApplicationStatus()))
            throw new IllegalArgumentException("合同获取申请尚未审核通过");
        CaseRecord row=access.require(application.getCaseId(),context,false,null);
        if (CaseRules.CANCELED.equals(row.getCaseStatus())) throw new IllegalArgumentException("案件已作废，不能获取合同");
        CaseContract contract=requireApprovedContract(row,application.getContractId());
        FileUploadVO file=filesByRelation(row.getId()).get(contract.getFileRelationId());
        if (file==null) throw new IllegalArgumentException("合同文件已失效");
        return file;
    }

    /** 获取申请只授权当前用户；结案一经提交便不再允许新增合同获取申请。 */
    private boolean canApply(CaseRecord row,RequestContext context) {
        if (CaseRules.CANCELED.equals(row.getCaseStatus())
                || CaseRules.hasSubmittedClosure(row.getCaseStatus())
                || CaseRules.isReadOnlyCaseStatus(row.getCaseStatus())) return false;
        if (users.getUserPermissionsInCurrentTenant(context.getUserId()).stream()
                .noneMatch(permission -> CaseRules.EDIT.equals(permission.getPerms()))) return false;
        try { access.requireHandler(row,context);return true; }
        catch (IllegalArgumentException denied) {
            try { access.requireAdministrator(context);return true; }
            catch (RuntimeException ignored) { return false; }
        }
    }

    /** 模板选项仅来源于本案已审核正式文件，不能提交其他案件或尚未审核的合同ID。 */
    private List<CaseContract> approvedContracts(CaseRecord row) {
        return contracts.selectList(new LambdaQueryWrapper<CaseContract>().eq(CaseContract::getTenantId,row.getTenantId())
                .eq(CaseContract::getCaseId,row.getId()).eq(CaseContract::getContractType,CaseRules.CONTRACT_FORMAL)
                .in(CaseContract::getContractStatus,CaseContractApplicationRules.APPROVED_STATUSES).eq(CaseContract::getDeleteFlag,0)
                .orderByDesc(CaseContract::getContractVersion).orderByDesc(CaseContract::getAppliedAt));
    }

    /** 每次获取都重新校验原合同，历史申请不能恢复已删除或被替换的文件。 */
    private CaseContract requireApprovedContract(CaseRecord row,String contractId) {
        return approvedContracts(row).stream().filter(contract -> contract.getId().equals(contractId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("请选择本案审核通过的正式合同模板"));
    }

    /** 附件仍以系统业务关联为准，不将申请表当作独立文件元数据源。 */
    private Map<String,FileUploadVO> filesByRelation(String caseId) {
        Map<String,FileUploadVO> result=new HashMap<>();
        files.listFilesByBiz(CaseRules.BIZ_TYPE,caseId).forEach(file -> result.put(file.getRelationId(),file));return result;
    }

    /** 自取地点来自当前租户资料，缺失地址时保留分所名称供用户识别。 */
    private String pickupLocation(RequestContext context) {
        var tenant=tenants.selectById(context.getTenantId());
        if (tenant==null) throw new IllegalArgumentException("当前分所资料不存在");
        String address=StringUtils.hasText(tenant.getCompanyAddress()) ? tenant.getCompanyAddress() : tenant.getWorkPlace();
        return tenant.getName()+(StringUtils.hasText(address) ? "（"+address+"）" : "");
    }

    /** 服务层校验条件必填，避免仅依赖HTTP Bean Validation或客户端切换取件方式。 */
    private void validate(CaseContractApplicationRequest.Apply request) {
        if (!CaseRules.CONTRACT_FORMAL.equals(request.contractType()) || request.copies()==null || request.copies()<1 || request.copies()>9999)
            throw new IllegalArgumentException("合同类型无效或合同份数不在1-9999范围");
        if (!CaseContractApplicationRules.DELIVERY_METHODS.contains(request.deliveryMethod())) throw new IllegalArgumentException("请选择取件方式");
        if (CaseContractApplicationRules.EXPRESS.equals(request.deliveryMethod())
                && (!StringUtils.hasText(request.recipientName()) || !StringUtils.hasText(request.recipientPhone())
                    || !StringUtils.hasText(request.recipientAddress()))) throw new IllegalArgumentException("快递取件需填写收件人、联系电话和收件地址");
    }

    /** 申请ID只在当前租户解析，案件范围由调用方按所属案件再校验。 */
    private CaseContractApplication requireApplication(String id,RequestContext context) {
        CaseContractApplication result=applications.selectOne(new LambdaQueryWrapper<CaseContractApplication>()
                .eq(CaseContractApplication::getId,id).eq(CaseContractApplication::getTenantId,context.getTenantId())
                .eq(CaseContractApplication::getDeleteFlag,0));
        if (result==null) throw new IllegalArgumentException("合同获取申请不存在或无权访问");
        return result;
    }

    /** 申请审核记入案件日志，审批记录自身仍是审核人、时间和意见的事实来源。 */
    private void saveReviewAction(CaseRecord row,CaseContractApplication application,RequestContext context) {
        var action=new CaseBusinessAction();action.setId(IdWorker.getIdStr());action.setTenantId(context.getTenantId());
        action.setCaseId(row.getId());action.setStageCode(CaseRules.STAGE_CONTRACT);action.setActionCode(CaseRules.ACTION_CONTRACT_APPLY);
        action.setActionStatus(application.getApplicationStatus());action.setRelatedType(CaseContractApplicationRules.RELATED_TYPE);
        action.setRelatedId(application.getId());action.setOperatorUserId(context.getUserId());action.setOperatorName(application.getReviewerName());
        action.setOperatedAt(application.getReviewedAt());action.setRemark(application.getReviewComment());
        EntityFillUtils.fillAuditFields(action,context,true);actions.insert(action);
    }

    /** 审核与案件主记录在同一事务串行化，递增版本使旧页面不能继续提交。 */
    private void updateCaseRevision(CaseRecord row,RequestContext context) {
        long previous=row.getRevision();
        int updated=records.update(null,new LambdaUpdateWrapper<CaseRecord>().eq(CaseRecord::getId,row.getId())
                .eq(CaseRecord::getTenantId,context.getTenantId()).eq(CaseRecord::getRevision,previous).eq(CaseRecord::getDeleteFlag,0)
                .set(CaseRecord::getRevision,previous+1).set(CaseRecord::getUpdateBy,context.getUsername())
                .set(CaseRecord::getUpdateTime,LocalDateTime.now()));
        if (updated!=1) throw new IllegalArgumentException("案件已更新，请刷新后重试");
        row.setRevision(previous+1);
    }

    private CaseContractApplicationVO toVO(CaseContractApplication application,CaseRecord row,RequestContext context,boolean reviewer) {
        var result=new CaseContractApplicationVO();result.setId(application.getId());result.setContractId(application.getContractId());
        result.setCaseId(row.getId());result.setCaseTitle(row.getCaseTitle());
        result.setFileName(application.getTemplateName());result.setCopies(application.getCopies());result.setDeliveryMethod(application.getDeliveryMethod());
        result.setPickupLocation(application.getPickupLocation());result.setRecipientName(application.getRecipientName());
        result.setRecipientPhone(application.getRecipientPhone());result.setRecipientAddress(application.getRecipientAddress());
        result.setRemark(application.getRemark());result.setApplicantName(application.getApplicantName());result.setAppliedAt(application.getAppliedAt());
        result.setApplicationStatus(application.getApplicationStatus());result.setRevision(application.getRevision());
        result.setReviewerUserId(application.getReviewerUserId());result.setReviewerName(application.getReviewerName());
        result.setReviewedAt(application.getReviewedAt());result.setReviewComment(application.getReviewComment());
        result.setCanReview(CaseApplicationRules.PENDING.equals(application.getApplicationStatus())
                && !CaseRules.CANCELED.equals(row.getCaseStatus())
                && !CaseRules.isReadOnlyCaseStatus(row.getCaseStatus()) && reviewer);
        result.setCanDownload(CaseApplicationRules.APPROVED.equals(application.getApplicationStatus())
                && Objects.equals(application.getApplicantUserId(),context.getUserId())
                && !CaseRules.CANCELED.equals(row.getCaseStatus()));
        return result;
    }

    private String trim(String value) { return StringUtils.hasText(value) ? value.trim() : null; }
}
