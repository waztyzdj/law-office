package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.*;
import com.lawoffice.casefile.mapper.*;
import com.lawoffice.casefile.req.CaseContractRequest;
import com.lawoffice.casefile.service.*;
import com.lawoffice.casefile.vo.CaseContractDetailVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.req.FileUploadReq;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.vo.FileUploadVO;
import com.lawoffice.util.EntityFillUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.*;

/** 合同文件、固定审核阶段与案件摘要的事务编排，附件生命周期复用系统文件服务。 */
@Service
@RequiredArgsConstructor
public class CaseContractServiceImpl implements ICaseContractService {
    private static final long MAX_FILE_SIZE=20L*1024*1024;
    private final ICaseAccessService access;
    private final ICaseReviewAccessService reviewAccess;
    private final ISysFilesService files;
    private final ICaseRiskNotificationService notifications;
    private final CaseRecordMapper records;
    private final CaseContractMapper contracts;
    private final CaseStageInstanceMapper stages;
    private final CaseBusinessActionMapper actions;
    private final IUserService users;
    private final ICaseNumberService numbers;

    @Override
    @Transactional(readOnly=true)
    public CaseContractDetailVO detail(String caseId,RequestContext context) {
        return buildDetail(access.require(caseId,context,false,null),context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseContractDetailVO upload(CaseContractRequest.Upload request,MultipartFile file,RequestContext context) {
        CaseRecord row=access.require(request.getCaseId(),context,true,request.getRevision());
        boolean preliminary=CaseRules.CONTRACT_PRELIMINARY.equals(request.getContractType());
        if (!preliminary && !CaseRules.CONTRACT_FORMAL.equals(request.getContractType())) {
            throw new IllegalArgumentException("合同类型无效");
        }
        requireContractStage(row);
        if (preliminary) {
            requireUnsubmitted(row);
            if (!canUploadPreliminary(row,context)) throw new IllegalArgumentException("仅有案件编辑权限的办理人员或管理员可上传预审合同");
        } else if (!reviewAccess.isRiskManager(context)) throw new IllegalArgumentException("仅风控主管可上传正式合同");
        if (file==null || file.isEmpty() || file.getSize()>MAX_FILE_SIZE) {
            throw new IllegalArgumentException("合同文件不能为空且不能超过20MB");
        }
        CaseStageInstance stage=preliminary ? null : pendingStage(row);
        if (!preliminary && (!CaseRules.CONTRACT_PENDING.equals(row.getCaseStatus()) || stage==null)) {
            throw new IllegalArgumentException("请先提交预审合同审核");
        }
        FileUploadReq upload=new FileUploadReq();upload.setBizType(CaseRules.BIZ_TYPE);
        upload.setBizId(row.getId());upload.setBizPurpose(CaseRules.CONTRACT_FILE_PURPOSE);
        String fileNo=numbers.allocateFileNumber(row,CaseRules.CONTRACT_FILE_PURPOSE);
        FileUploadVO uploaded=files.uploadFile(context.getUsername(),file,upload);
        numbers.assignFileNumber(row,uploaded,fileNo);
        if (!StringUtils.hasText(uploaded.getRelationId())) throw new IllegalStateException("合同文件关联创建失败");
        CaseContract contract=new CaseContract();contract.setId(IdWorker.getIdStr());
        contract.setTenantId(row.getTenantId());contract.setCaseId(row.getId());
        String fileName=uploaded.getFileName();
        contract.setContractName(fileName!=null && fileName.length()>200 ? fileName.substring(0,200) : fileName);
        contract.setContractType(request.getContractType());contract.setContractStatus(preliminary ? "draft" : "pending");
        contract.setContractVersion(preliminary ? nextAttemptNo(row) : stage.getAttemptNo());contract.setFileRelationId(uploaded.getRelationId());
        contract.setApplicantUserId(context.getUserId());contract.setApplicantName(reviewAccess.operatorName(context));
        contract.setAppliedAt(LocalDateTime.now());contract.setRequiredFlag(1);
        if (preliminary) replaceContracts(row,draftContracts(row),context);
        else replaceContracts(row,currentContracts(row,stage).stream()
                .filter(previous -> CaseRules.CONTRACT_FORMAL.equals(previous.getContractType())).toList(),context);
        EntityFillUtils.fillAuditFields(contract,context,true);contracts.insert(contract);
        recordAction(row,stage,contract.getId(),preliminary ? CaseRules.ACTION_CONTRACT_UPLOAD_PRELIMINARY
                : CaseRules.ACTION_CONTRACT_UPLOAD_FORMAL,preliminary ? "created" : "submitted",null,context);
        row.setCurrentStage(CaseRules.STAGE_CONTRACT);
        updateCase(row,context);
        return buildDetail(row,context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseContractDetailVO submit(CaseContractRequest.Submit request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        requireUnsubmitted(row);
        if (!canUploadPreliminary(row,context)) throw new IllegalArgumentException("仅有案件编辑权限的办理人员或管理员可提交合同审核");
        if (pendingStage(row)!=null) throw new IllegalArgumentException("案件已有待审核合同，请刷新");
        Set<String> validRelationIds=activeRelationIds(row);
        List<CaseContract> drafts=draftContracts(row).stream()
                .filter(contract -> validRelationIds.contains(contract.getFileRelationId())).toList();
        if (drafts.isEmpty()) throw new IllegalArgumentException("请先上传有效预审合同，再提交审核");
        CaseStageInstance stage=createStage(row,context);
        for (CaseContract contract:drafts) {
            contract.setContractStatus("pending");contract.setContractVersion(stage.getAttemptNo());
            EntityFillUtils.fillAuditFields(contract,context,false);contracts.updateById(contract);
            recordAction(row,stage,contract.getId(),CaseRules.ACTION_CONTRACT_SUBMIT,"submitted",null,context);
        }
        notifications.sendContract(row,stage,context);
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);row.setCurrentStage(CaseRules.STAGE_CONTRACT);
        updateCase(row,context);
        return buildDetail(row,context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseContractDetailVO approve(CaseContractRequest.Approve request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        if (!reviewAccess.isRiskManager(context)) throw new IllegalArgumentException("仅风控主管可审核合同");
        if (!CaseRules.CONTRACT_PENDING.equals(row.getCaseStatus())) throw new IllegalArgumentException("仅待审核合同可以通过");
        CaseStageInstance stage=pendingStage(row);
        if (stage==null) throw new IllegalArgumentException("找不到待审核的合同提交记录");
        List<CaseContract> current=currentContracts(row,stage);
        Set<String> validRelationIds=new HashSet<>();
        files.listFilesByBiz(CaseRules.BIZ_TYPE,row.getId()).forEach(file -> validRelationIds.add(file.getRelationId()));
        if (current.stream().noneMatch(contract -> CaseRules.CONTRACT_FORMAL.equals(contract.getContractType())
                && validRelationIds.contains(contract.getFileRelationId()))) {
            throw new IllegalArgumentException("请先上传本次审核的正式合同，再通过审核");
        }
        if (current.stream().noneMatch(contract -> CaseRules.CONTRACT_PRELIMINARY.equals(contract.getContractType())
                && validRelationIds.contains(contract.getFileRelationId()))) {
            throw new IllegalArgumentException("本次审核缺少有效预审合同，不能通过");
        }
        LocalDateTime now=LocalDateTime.now();String name=reviewAccess.operatorName(context);
        for (CaseContract contract:current) {
            contract.setContractStatus("effective");contract.setEffectiveAt(now);contract.setReviewedAt(now);
            contract.setReviewUserId(context.getUserId());contract.setReviewComment(request.comment());
            EntityFillUtils.fillAuditFields(contract,context,false);contracts.updateById(contract);
        }
        stage.setStageStatus("approved");stage.setReviewerUserId(context.getUserId());stage.setReviewerName(name);
        stage.setReviewedAt(now);stage.setReviewComment(request.comment());stage.setRevision(stage.getRevision()+1);
        EntityFillUtils.fillAuditFields(stage,context,false);stages.updateById(stage);
        row.setCaseStatus(CaseRules.CONTRACT_EFFECTIVE);row.setCurrentStage(CaseRules.STAGE_CLOSING);
        recordAction(row,stage,null,CaseRules.ACTION_CONTRACT_APPROVE,"approved",request.comment(),context);
        notifications.complete(stage,context);updateCase(row,context);
        return buildDetail(row,context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseContractDetailVO reject(CaseContractRequest.Reject request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        if (!reviewAccess.isRiskManager(context)) throw new IllegalArgumentException("仅风控主管可退回合同");
        if (!CaseRules.CONTRACT_PENDING.equals(row.getCaseStatus())) throw new IllegalArgumentException("仅待审核合同可以退回");
        String comment=request.comment()==null ? "" : request.comment().trim();
        if (comment.isEmpty()) throw new IllegalArgumentException("退回时请填写原因");
        if (comment.length()>2000) throw new IllegalArgumentException("退回原因最多2000个字符");
        CaseStageInstance stage=pendingStage(row);
        if (stage==null) throw new IllegalArgumentException("找不到待审核的合同提交记录");
        LocalDateTime now=LocalDateTime.now();String name=reviewAccess.operatorName(context);
        for (CaseContract contract:currentContracts(row,stage)) {
            contract.setContractStatus("rejected");contract.setReviewedAt(now);
            contract.setReviewUserId(context.getUserId());contract.setReviewComment(comment);
            // 退回尝试仅保留审计，重新上传的新轮次才承担当次结案前必须生效的约束。
            contract.setRequiredFlag(0);
            EntityFillUtils.fillAuditFields(contract,context,false);contracts.updateById(contract);
        }
        stage.setStageStatus("rejected");stage.setReviewerUserId(context.getUserId());stage.setReviewerName(name);
        stage.setReviewedAt(now);stage.setReviewComment(comment);stage.setRevision(stage.getRevision()+1);
        EntityFillUtils.fillAuditFields(stage,context,false);stages.updateById(stage);
        row.setCaseStatus(CaseRules.CONTRACT_REJECTED);row.setCurrentStage(CaseRules.STAGE_CONTRACT);
        recordAction(row,stage,null,CaseRules.ACTION_CONTRACT_REJECT,"rejected",comment,context);
        notifications.complete(stage,context);updateCase(row,context);
        return buildDetail(row,context);
    }

    /** 尚未完成的合同阶段允许追加文件，其他阶段禁止通过上传入口回退案件摘要。 */
    private void requireContractStage(CaseRecord row) {
        if (!Set.of(CaseRules.INTAKE_APPROVED,CaseRules.CONTRACT_PENDING,CaseRules.CONTRACT_REJECTED).contains(row.getCaseStatus())) {
            throw new IllegalArgumentException("案件当前不在可上传合同的阶段");
        }
    }

    /** 提交后的预审材料固定，避免办理人在风控审核期间替换已下载的合同。 */
    private void requireUnsubmitted(CaseRecord row) {
        if (!Set.of(CaseRules.INTAKE_APPROVED,CaseRules.CONTRACT_REJECTED).contains(row.getCaseStatus())) {
            throw new IllegalArgumentException("合同已提交或当前阶段不允许保存预审合同");
        }
    }

    /** 仅替换尚未进入任何阶段实例的预审草稿，历史提交轮和正式合同均不受影响。 */
    private List<CaseContract> draftContracts(CaseRecord row) {
        return contracts.selectList(new LambdaQueryWrapper<CaseContract>()
                .eq(CaseContract::getTenantId,row.getTenantId()).eq(CaseContract::getCaseId,row.getId())
                .eq(CaseContract::getContractType,CaseRules.CONTRACT_PRELIMINARY).eq(CaseContract::getContractStatus,"draft")
                .eq(CaseContract::getDeleteFlag,0)
                .notExists("SELECT 1 FROM case_business_action a WHERE a.tenant_id=case_contract.tenant_id "
                        + "AND a.case_id=case_contract.case_id AND a.related_type='contract' AND a.related_id=case_contract.id "
                        + "AND a.stage_instance_id IS NOT NULL AND a.delete_flag=0"));
    }

    /** 只解除调用方已限定的草稿或本轮正式关联，保留历史轮次与系统文件对象。 */
    private void replaceContracts(CaseRecord row,List<CaseContract> previousContracts,RequestContext context) {
        Set<String> active=activeRelationIds(row);
        for (CaseContract previous:previousContracts) {
            if (active.remove(previous.getFileRelationId())) files.unbindFile(context.getUsername(),previous.getFileRelationId());
            EntityFillUtils.fillDeleteFields(previous,context.getUsername());contracts.updateById(previous);
        }
    }

    /** 只把本租户本案仍有效的文件关联作为可提交与可替换材料。 */
    private Set<String> activeRelationIds(CaseRecord row) {
        Set<String> result=new HashSet<>();
        files.listFilesByBiz(CaseRules.BIZ_TYPE,row.getId()).forEach(file -> result.add(file.getRelationId()));
        return result;
    }

    /** 当前轮以阶段实例的动作关联为权威来源，避免历史正式合同被下一轮误用。 */
    private List<CaseContract> currentContracts(CaseRecord row,CaseStageInstance stage) {
        List<String> ids=actions.selectList(new LambdaQueryWrapper<CaseBusinessAction>()
                .eq(CaseBusinessAction::getTenantId,row.getTenantId()).eq(CaseBusinessAction::getCaseId,row.getId())
                .eq(CaseBusinessAction::getStageInstanceId,stage.getId()).eq(CaseBusinessAction::getRelatedType,"contract")
                .eq(CaseBusinessAction::getDeleteFlag,0)).stream().map(CaseBusinessAction::getRelatedId)
                .filter(StringUtils::hasText).distinct().toList();
        if (ids.isEmpty()) return List.of();
        return contracts.selectList(new LambdaQueryWrapper<CaseContract>().eq(CaseContract::getTenantId,row.getTenantId())
                .eq(CaseContract::getCaseId,row.getId()).eq(CaseContract::getDeleteFlag,0).in(CaseContract::getId,ids));
    }

    /** 主案件行锁序列化提交，同一案件同一轮只创建一个待审阶段。 */
    private CaseStageInstance pendingStage(CaseRecord row) {
        return stages.selectOne(new LambdaQueryWrapper<CaseStageInstance>().eq(CaseStageInstance::getTenantId,row.getTenantId())
                .eq(CaseStageInstance::getCaseId,row.getId()).eq(CaseStageInstance::getStageCode,CaseRules.STAGE_CONTRACT)
                .eq(CaseStageInstance::getStageStatus,"pending").eq(CaseStageInstance::getDeleteFlag,0)
                .orderByDesc(CaseStageInstance::getAttemptNo).last("LIMIT 1"));
    }

    /** 新尝试追加保存，既有阶段与文件历史不覆盖。 */
    private CaseStageInstance createStage(CaseRecord row,RequestContext context) {
        int nextAttempt=nextAttemptNo(row);
        CaseStageInstance stage=new CaseStageInstance();stage.setId(IdWorker.getIdStr());stage.setTenantId(row.getTenantId());
        stage.setCaseId(row.getId());stage.setStageCode(CaseRules.STAGE_CONTRACT);stage.setStageStatus("pending");
        stage.setAttemptNo(nextAttempt);stage.setRevision(0L);
        stage.setSubmitterUserId(context.getUserId());stage.setSubmitterName(reviewAccess.operatorName(context));
        stage.setSubmittedAt(LocalDateTime.now());EntityFillUtils.fillAuditFields(stage,context,true);stages.insert(stage);
        return stage;
    }

    /** 草稿预览版本与下一次提交阶段尝试保持一致，最终编号仍以提交时锁内结果为准。 */
    private int nextAttemptNo(CaseRecord row) {
        CaseStageInstance previous=stages.selectOne(new LambdaQueryWrapper<CaseStageInstance>()
                .eq(CaseStageInstance::getTenantId,row.getTenantId()).eq(CaseStageInstance::getCaseId,row.getId())
                .eq(CaseStageInstance::getStageCode,CaseRules.STAGE_CONTRACT).eq(CaseStageInstance::getDeleteFlag,0)
                .orderByDesc(CaseStageInstance::getAttemptNo).last("LIMIT 1"));
        return previous==null ? 1 : previous.getAttemptNo()+1;
    }

    /** 文件元数据一次读取并按关联ID组装；不把存储对象地址暴露给合同页面。 */
    private CaseContractDetailVO buildDetail(CaseRecord row,RequestContext context) {
        var result=new CaseContractDetailVO();result.setCaseId(row.getId());result.setRevision(row.getRevision());
        Map<String,FileUploadVO> byRelation=new HashMap<>();
        files.listFilesByBiz(CaseRules.BIZ_TYPE,row.getId()).forEach(file -> byRelation.put(file.getRelationId(),file));
        List<CaseContractDetailVO.ContractFile> preliminary=new ArrayList<>(),formal=new ArrayList<>();
        Set<Integer> formalVersions=new HashSet<>();
        for (CaseContract contract:contracts.selectList(new LambdaQueryWrapper<CaseContract>()
                .eq(CaseContract::getTenantId,row.getTenantId()).eq(CaseContract::getCaseId,row.getId())
                .eq(CaseContract::getDeleteFlag,0).orderByDesc(CaseContract::getAppliedAt).orderByDesc(CaseContract::getId))) {
            FileUploadVO file=byRelation.get(contract.getFileRelationId());
            var item=new CaseContractDetailVO.ContractFile();item.setId(contract.getId());
            item.setFileId(file==null ? null : file.getFileId());item.setFileName(file==null ? contract.getContractName() : file.getFileName());
            item.setFileNo(file==null ? null : file.getFileNo());
            item.setFileSize(file==null ? null : file.getFileSize());item.setContentType(file==null ? null : file.getFileType());
            item.setApplicantName(contract.getApplicantName());item.setAppliedAt(contract.getAppliedAt());
            item.setContractType(contract.getContractType());item.setContractStatus(contract.getContractStatus());
            item.setContractVersion(contract.getContractVersion());
            if (CaseRules.CONTRACT_PRELIMINARY.equals(contract.getContractType())) preliminary.add(item);
            // 兼容旧轮次曾追加多份正式合同的数据；按上传时间仅展示本轮最新文件。
            if (CaseRules.CONTRACT_FORMAL.equals(contract.getContractType()) && formalVersions.add(contract.getContractVersion())) formal.add(item);
        }
        result.setPreliminaryContracts(preliminary);result.setFormalContracts(formal);
        boolean uploading=Set.of(CaseRules.INTAKE_APPROVED,CaseRules.CONTRACT_REJECTED).contains(row.getCaseStatus());
        result.setCanUploadPreliminary(uploading && canUploadPreliminary(row,context));
        result.setCanSubmit(result.isCanUploadPreliminary() && draftContracts(row).stream()
                .anyMatch(contract -> byRelation.containsKey(contract.getFileRelationId())) && pendingStage(row)==null);
        CaseStageInstance pending=CaseRules.CONTRACT_PENDING.equals(row.getCaseStatus()) ? pendingStage(row) : null;
        result.setCanUploadFormal(pending!=null && reviewAccess.isRiskManager(context));
        result.setCanReject(result.isCanUploadFormal());
        if (result.isCanUploadFormal()) {
            List<CaseContract> current=currentContracts(row,pending);
            result.setCanApprove(List.of(CaseRules.CONTRACT_PRELIMINARY,CaseRules.CONTRACT_FORMAL).stream().allMatch(type ->
                    current.stream().anyMatch(contract -> type.equals(contract.getContractType()) && byRelation.containsKey(contract.getFileRelationId()))));
        }
        return result;
    }

    /** 预审材料由具备编辑权限的本案办理人员或当前租户管理员维护。 */
    private boolean canUploadPreliminary(CaseRecord row,RequestContext context) {
        if (users.getUserPermissionsInCurrentTenant(context.getUserId()).stream()
                .noneMatch(permission -> CaseRules.EDIT.equals(permission.getPerms()))) return false;
        try { access.requireHandler(row,context);return true; }
        catch (IllegalArgumentException ex) {
            try { access.requireAdministrator(context);return true; }
            catch (RuntimeException denied) { return false; }
        }
    }

    /** 文件、阶段和案件摘要在同一主记录锁及版本号下更新。 */
    private void updateCase(CaseRecord row,RequestContext context) {
        long previous=row.getRevision();row.setRevision(previous+1);EntityFillUtils.fillAuditFields(row,context,false);
        int updated=records.update(null,new LambdaUpdateWrapper<CaseRecord>()
                .eq(CaseRecord::getId,row.getId()).eq(CaseRecord::getTenantId,row.getTenantId())
                .eq(CaseRecord::getRevision,previous).eq(CaseRecord::getDeleteFlag,0)
                .set(CaseRecord::getCaseStatus,row.getCaseStatus()).set(CaseRecord::getCurrentStage,row.getCurrentStage())
                .set(CaseRecord::getRevision,row.getRevision()).set(CaseRecord::getUpdateBy,context.getUsername())
                .set(CaseRecord::getUpdateTime,row.getUpdateTime()));
        if (updated!=1) throw new IllegalArgumentException("案件已更新，请刷新后重试");
    }

    /** 合同动作关联阶段实例和合同ID，供本轮审核校验和案件日志复用。 */
    private void recordAction(CaseRecord row,CaseStageInstance stage,String contractId,String code,String status,
                              String comment,RequestContext context) {
        var action=new CaseBusinessAction();action.setId(IdWorker.getIdStr());action.setTenantId(row.getTenantId());
        action.setCaseId(row.getId());action.setStageInstanceId(stage==null ? null : stage.getId());action.setStageCode(CaseRules.STAGE_CONTRACT);
        action.setActionCode(code);action.setActionStatus(status);action.setRelatedType("contract");action.setRelatedId(contractId);
        action.setOperatorUserId(context.getUserId());action.setOperatorName(reviewAccess.operatorName(context));
        action.setOperatedAt(LocalDateTime.now());action.setRemark(comment);EntityFillUtils.fillAuditFields(action,context,true);
        actions.insert(action);
    }
}
