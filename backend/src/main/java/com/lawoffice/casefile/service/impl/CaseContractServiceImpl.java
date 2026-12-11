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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

/** 合同文件、固定审核阶段与案件摘要的事务编排，附件生命周期复用系统文件服务。 */
@Service
@RequiredArgsConstructor
public class CaseContractServiceImpl implements ICaseContractService {
    private static final long MAX_FILE_SIZE=20L*1024*1024;
    private static final byte[] PDF_HEADER="%PDF-".getBytes(StandardCharsets.US_ASCII);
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
        if (!CaseRules.CONTRACT_FORMAL.equals(request.getContractType())) throw new IllegalArgumentException("仅支持上传正式合同");
        if (!reviewAccess.isRiskManager(context)) throw new IllegalArgumentException("仅风控主管可上传正式合同");
        if (!CaseRules.CONTRACT_PENDING.equals(row.getCaseStatus())) throw new IllegalArgumentException("案件当前不在合同待审核阶段");
        CaseStageInstance stage=pendingStage(row);
        if (stage==null) throw new IllegalArgumentException("找不到待审核的合同提交记录");
        validateFormalPdf(file);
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
        contract.setContractType(CaseRules.CONTRACT_FORMAL);contract.setContractStatus("pending");
        contract.setContractVersion(stage.getAttemptNo());contract.setFileRelationId(uploaded.getRelationId());
        contract.setApplicantUserId(context.getUserId());contract.setApplicantName(reviewAccess.operatorName(context));
        contract.setAppliedAt(LocalDateTime.now());contract.setRequiredFlag(1);
        replaceContracts(row,formalContracts(currentContracts(row,stage)),context);
        EntityFillUtils.fillAuditFields(contract,context,true);contracts.insert(contract);
        recordAction(row,stage,contract.getId(),CaseRules.ACTION_CONTRACT_UPLOAD_FORMAL,"submitted",null,context);
        row.setCurrentStage(CaseRules.STAGE_CONTRACT);
        updateCase(row,context);
        return buildDetail(row,context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseContractDetailVO submit(CaseContractRequest.Submit request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        if (!canStartReview(row)) throw new IllegalArgumentException("仅退回或历史待提交的合同可提交审核");
        if (!canSubmit(row,context)) throw new IllegalArgumentException("仅本案主办律师可提交合同审核");
        startReview(row,context);
        updateCase(row,context);
        return buildDetail(row,context);
    }

    @Override
    public void startReview(CaseRecord row,RequestContext context) {
        if (pendingStage(row)!=null) throw new IllegalArgumentException("案件已有待审核合同，请刷新");
        CaseStageInstance stage=createStage(row,context);
        recordAction(row,stage,null,CaseRules.ACTION_CONTRACT_SUBMIT,"submitted",null,context);
        row.setCaseStatus(CaseRules.CONTRACT_PENDING);
        row.setCurrentStage(CaseRules.STAGE_CONTRACT);
        notifications.sendContract(row,stage,context);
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
        if (!canApproveFiles(current,filesByRelation(row))) {
            throw new IllegalArgumentException("请先上传本次审核的 PDF 正式合同，再通过审核");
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

    /** 旧流程已通过收案或本轮已退回时，主办可以手动将案件送回风控。 */
    private boolean canStartReview(CaseRecord row) {
        return Set.of(CaseRules.INTAKE_APPROVED,CaseRules.CONTRACT_REJECTED).contains(row.getCaseStatus());
    }

    /** 浏览器可能以通用二进制类型上传，始终同时核对扩展名及 PDF 文件头。 */
    private void validateFormalPdf(MultipartFile file) {
        if (file==null || file.isEmpty() || file.getSize()>MAX_FILE_SIZE) {
            throw new IllegalArgumentException("合同文件不能为空且不能超过20MB");
        }
        String mime=file.getContentType();
        if (!hasPdfExtension(file.getOriginalFilename()) || (StringUtils.hasText(mime)
                && !Set.of("application/pdf","application/octet-stream").contains(mime.split(";",2)[0].trim().toLowerCase(Locale.ROOT)))) {
            throw new IllegalArgumentException("正式合同仅支持 PDF 格式");
        }
        try (var input=file.getInputStream()) {
            if (!Arrays.equals(PDF_HEADER,input.readNBytes(PDF_HEADER.length))) {
                throw new IllegalArgumentException("正式合同文件内容不是 PDF 格式");
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("无法读取正式合同，请重新上传",ex);
        }
    }

    private boolean hasPdfExtension(String name) {
        return "pdf".equalsIgnoreCase(StringUtils.getFilenameExtension(name));
    }

    /** 旧流程遗留的非 PDF 或已失效的本轮文件需要替换后才能通过。 */
    private boolean canApproveFiles(List<CaseContract> current,Map<String,FileUploadVO> byRelation) {
        List<CaseContract> formal=formalContracts(current);
        return !formal.isEmpty() && formal.stream().allMatch(contract -> {
            FileUploadVO file=byRelation.get(contract.getFileRelationId());
            return file!=null && hasPdfExtension(file.getFileName());
        });
    }

    /** 历史审核轮可能另含已提交的预审材料，正式文件的核验和替换均按类型限定。 */
    private List<CaseContract> formalContracts(List<CaseContract> current) {
        return current.stream().filter(contract -> CaseRules.CONTRACT_FORMAL.equals(contract.getContractType())).toList();
    }

    /** 只解除本轮正式合同的关联，同时保留历史轮次与系统文件对象。 */
    private void replaceContracts(CaseRecord row,List<CaseContract> previousContracts,RequestContext context) {
        Set<String> active=filesByRelation(row).keySet();
        for (CaseContract previous:previousContracts) {
            if (active.remove(previous.getFileRelationId())) files.unbindFile(context.getUsername(),previous.getFileRelationId());
            EntityFillUtils.fillDeleteFields(previous,context.getUsername());contracts.updateById(previous);
        }
    }

    /** 根据本案有效的文件关联整理元数据，供审核校验、替换和详情展示使用。 */
    private Map<String,FileUploadVO> filesByRelation(CaseRecord row) {
        Map<String,FileUploadVO> result=new HashMap<>();
        files.listFilesByBiz(CaseRules.BIZ_TYPE,row.getId()).forEach(file -> result.put(file.getRelationId(),file));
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

    /** 主记录锁内按最近一次合同尝试递增，保证退回重提拥有独立审核轮。 */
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
        Map<String,FileUploadVO> byRelation=filesByRelation(row);
        List<CaseContractDetailVO.ContractFile> formal=new ArrayList<>();
        Set<Integer> formalVersions=new HashSet<>();
        for (CaseContract contract:contracts.selectList(new LambdaQueryWrapper<CaseContract>()
                .eq(CaseContract::getTenantId,row.getTenantId()).eq(CaseContract::getCaseId,row.getId())
                .eq(CaseContract::getContractType,CaseRules.CONTRACT_FORMAL)
                .eq(CaseContract::getDeleteFlag,0).orderByDesc(CaseContract::getAppliedAt).orderByDesc(CaseContract::getId))) {
            FileUploadVO file=byRelation.get(contract.getFileRelationId());
            var item=new CaseContractDetailVO.ContractFile();item.setId(contract.getId());
            item.setFileId(file==null ? null : file.getFileId());item.setFileName(file==null ? contract.getContractName() : file.getFileName());
            item.setFileNo(file==null ? null : file.getFileNo());
            item.setFileSize(file==null ? null : file.getFileSize());item.setContentType(file==null ? null : file.getFileType());
            item.setApplicantName(contract.getApplicantName());item.setAppliedAt(contract.getAppliedAt());
            item.setContractType(contract.getContractType());item.setContractStatus(contract.getContractStatus());
            item.setContractVersion(contract.getContractVersion());
            // 兼容旧轮次曾追加多份正式合同的数据；按上传时间仅展示本轮最新文件。
            if (formalVersions.add(contract.getContractVersion())) formal.add(item);
        }
        result.setFormalContracts(formal);
        result.setCanSubmit(canStartReview(row) && canSubmit(row,context) && pendingStage(row)==null);
        CaseStageInstance pending=CaseRules.CONTRACT_PENDING.equals(row.getCaseStatus()) ? pendingStage(row) : null;
        result.setCanUploadFormal(pending!=null && reviewAccess.isRiskManager(context));
        result.setCanReject(result.isCanUploadFormal());
        if (result.isCanUploadFormal()) {
            List<CaseContract> current=currentContracts(row,pending);
            result.setCanApprove(canApproveFiles(current,byRelation));
        }
        return result;
    }

    /** 合同退回或历史案件补提交要求本案主办身份和案件编辑权限。 */
    private boolean canSubmit(CaseRecord row,RequestContext context) {
        if (users.getUserPermissionsInCurrentTenant(context.getUserId()).stream()
                .noneMatch(permission -> CaseRules.EDIT.equals(permission.getPerms()))) return false;
        try { access.requireHandler(row,context);return true; }
        catch (IllegalArgumentException denied) { return false; }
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
        action.setCaseId(row.getId());action.setStageInstanceId(stage.getId());action.setStageCode(CaseRules.STAGE_CONTRACT);
        action.setActionCode(code);action.setActionStatus(status);action.setRelatedType("contract");action.setRelatedId(contractId);
        action.setOperatorUserId(context.getUserId());action.setOperatorName(reviewAccess.operatorName(context));
        action.setOperatedAt(LocalDateTime.now());action.setRemark(comment);EntityFillUtils.fillAuditFields(action,context,true);
        actions.insert(action);
    }
}
