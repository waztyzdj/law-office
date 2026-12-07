package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseBusinessAction;
import com.lawoffice.casefile.entity.CaseContract;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseOpinion;
import com.lawoffice.casefile.entity.CaseStageInstance;
import com.lawoffice.casefile.mapper.CaseBusinessActionMapper;
import com.lawoffice.casefile.mapper.CaseContractMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.mapper.CaseOpinionMapper;
import com.lawoffice.casefile.mapper.CaseStageInstanceMapper;
import com.lawoffice.casefile.req.CaseLifecycleRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseIntakeService;
import com.lawoffice.casefile.service.ICaseFileService;
import com.lawoffice.casefile.service.ICaseLifecycleService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.ICaseRiskNotificationService;
import com.lawoffice.casefile.vo.CaseLifecycleDetailVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.util.EntityFillUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 案件详情工作台的四阶段运行时服务。
 * 阶段实例和动作记录是追加审计，案件主表只保存当前摘要和并发版本。
 */
@Service
@RequiredArgsConstructor
public class CaseLifecycleServiceImpl implements ICaseLifecycleService {
    private final ICaseAccessService access;
    private final ICaseIntakeService intake;
    private final CaseRecordMapper records;
    private final CaseStageInstanceMapper stages;
    private final CaseBusinessActionMapper actions;
    private final CaseContractMapper contracts;
    private final JdbcTemplate jdbc;
    private final CaseOpinionMapper opinions;
    private final ICaseReviewAccessService reviewAccess;
    private final ICaseRiskNotificationService notifications;
    private final ICaseFileService caseFiles;

    @Override
    @Transactional(readOnly = true)
    public CaseLifecycleDetailVO detail(String caseId, RequestContext context) {
        CaseRecord row = access.require(caseId, context, false, null);
        return buildDetail(row, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseLifecycleDetailVO saveInsight(CaseLifecycleRequest.InsightSave request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        if (!caseFiles.canEditClosureMaterials(row,context))
            throw new IllegalArgumentException("仅有案件编辑权限的办理人员或管理员可在结案提交前填写心得");
        if (request.insight()==null || request.insight().length()>2000)
            throw new IllegalArgumentException("律师心得最多2000个字符，可留空");
        row.setLawyerInsight(blankToNull(request.insight()));
        updateCase(row,context);
        return buildDetail(row,context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseLifecycleDetailVO action(CaseLifecycleRequest.Action request, RequestContext context) {
        String actionCode = request.actionCode();
        CaseRecord row;
        if (CaseRules.ACTION_ARCHIVE_SUBMIT.equals(actionCode)) {
            row=access.require(request.caseId(),context,false,null);
            CaseBusinessAction replay=findIdempotent(row,request.idempotencyKey());
            if (replay!=null) return buildDetail(row,context);
            row=access.requireArchiveSubmission(request.caseId(),context,request.revision());
        } else {
            row=access.require(request.caseId(),context,!CaseRules.ACTION_CASE_EXPORT.equals(actionCode),null);
        }
        if (!CaseRules.ACTION_TITLES.containsKey(actionCode)) {
            throw new IllegalArgumentException("案件动作不受支持");
        }
        if (List.of(CaseRules.ACTION_INTAKE_APPROVE,CaseRules.ACTION_INTAKE_REJECT,
                CaseRules.ACTION_CLOSURE_APPROVE,CaseRules.ACTION_CLOSURE_REJECT,
                CaseRules.ACTION_RISK_OPINION_SAVE,CaseRules.ACTION_FINANCE_OPINION_SAVE,
                CaseRules.ACTION_CONTRACT_UPLOAD_PRELIMINARY,CaseRules.ACTION_CONTRACT_UPLOAD_FORMAL,
                CaseRules.ACTION_CONTRACT_APPROVE,CaseRules.ACTION_CONTRACT_REJECT,
                CaseRules.ACTION_CONTRACT_SUBMIT,CaseRules.ACTION_CONTRACT_WITHDRAW,
                CaseRules.ACTION_CONTRACT_APPLY,CaseRules.ACTION_LETTER_APPLY,CaseRules.ACTION_RECEIPT_RECORD).contains(actionCode)
                || (isContractStageStatus(row.getCaseStatus()) && List.of(CaseRules.ACTION_LETTER_APPLY,CaseRules.ACTION_CLOSURE_APPLY).contains(actionCode))) {
            throw new IllegalArgumentException("请通过对应业务栏目的上传或审核入口执行此动作");
        }
        CaseBusinessAction existing = findIdempotent(row, request.idempotencyKey());
        if (existing != null) {
            return buildDetail(row, context);
        }
        if (!Objects.equals(request.revision(), row.getRevision())) {
            throw new IllegalArgumentException("案件已更新，请刷新后重试");
        }
        if (CaseRules.ACTION_CASE_EXPORT.equals(actionCode)) {
            saveAction(row, null, request, context, "completed");
            return buildDetail(row, context);
        }
        if (List.of(CaseRules.ACTION_EDIT_DRAFT,CaseRules.ACTION_INTAKE_COLLECT,
                CaseRules.ACTION_INTAKE_SUBMIT).contains(actionCode)) {
            access.requireDraftHandler(row,context);
        } else {
            requireOperator(row, context, CaseRules.ACTION_CASE_CANCEL.equals(actionCode));
        }
        if (CaseRules.ACTION_ARCHIVE_SUBMIT.equals(actionCode)) access.requireHandler(row,context);
        validateAction(row, actionCode);

        CaseStageInstance stage = null;
        String actionStatus = "created";
        if (CaseRules.ACTION_ARCHIVE_SUBMIT.equals(actionCode)) {
            stage=createArchiveStage(row,context);
            actionStatus="completed";
            applySubmission(row,actionCode);
            saveArchiveRecord(row,stage,context);
        } else if (CaseRules.ACTION_INTAKE_SUBMIT.equals(actionCode)
                || CaseRules.ACTION_CONTRACT_SUBMIT.equals(actionCode)
                || CaseRules.ACTION_CLOSURE_SUBMIT.equals(actionCode)) {
            String stageCode = stageForSubmission(actionCode);
            stage = createPendingStage(row, stageCode, context);
            actionStatus = "submitted";
            applySubmission(row, actionCode);
            if (CaseRules.ACTION_INTAKE_SUBMIT.equals(actionCode)) notifications.send(row,stage,context);
            if (CaseRules.ACTION_CLOSURE_SUBMIT.equals(actionCode)) {
                notifications.send(row,stage,context);
                saveClosureApplication(row,stage,context);
            }
        } else if (CaseRules.ACTION_INTAKE_WITHDRAW.equals(actionCode)
                || CaseRules.ACTION_CONTRACT_WITHDRAW.equals(actionCode)
                || CaseRules.ACTION_CLOSURE_WITHDRAW.equals(actionCode)) {
            stage = withdrawLatestStage(row, stageForWithdrawal(actionCode), context);
            actionStatus = "withdrawn";
            applyWithdrawal(row, actionCode);
            if (CaseRules.ACTION_INTAKE_WITHDRAW.equals(actionCode)
                    || CaseRules.ACTION_CLOSURE_WITHDRAW.equals(actionCode)) notifications.complete(stage,context);
            if (CaseRules.ACTION_CLOSURE_WITHDRAW.equals(actionCode)) {
                jdbc.update("UPDATE case_close_application SET close_status='withdrawn',revision=revision+1,"
                        + "update_by=?,update_time=? WHERE tenant_id=? AND case_id=? AND stage_instance_id=? AND delete_flag=0",
                        context.getUsername(),LocalDateTime.now(),row.getTenantId(),row.getId(),stage.getId());
            }
        } else if (CaseRules.ACTION_CASE_CANCEL.equals(actionCode)) {
            row.setCaseStatus(CaseRules.CANCELED);
            actionStatus = "completed";
        }

        saveAction(row, stage, request, context, actionStatus);
        updateCase(row, context);
        return buildDetail(row, context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseLifecycleDetailVO review(CaseLifecycleRequest.Review request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        if (!reviewAccess.isRiskManager(context)) throw new IllegalArgumentException("仅风控主管可审核收案");
        if (!List.of(CaseRules.REVIEW_APPROVE,CaseRules.REVIEW_REJECT).contains(request.result())) {
            throw new IllegalArgumentException("审核结果无效");
        }
        requireStatus(row.getCaseStatus(),CaseRules.REVIEW,"仅待风控审核案件可以审核");
        boolean approved=CaseRules.REVIEW_APPROVE.equals(request.result());
        String comment=blankToNull(request.comment());
        if (!approved && comment==null) throw new IllegalArgumentException("退回时请填写风控意见");
        if (comment==null) comment="同意";
        CaseStageInstance stage=requirePendingIntakeStage(row);
        String name=reviewAccess.operatorName(context);
        stage.setStageStatus(approved ? "approved" : "rejected");
        stage.setReviewerUserId(context.getUserId());
        stage.setReviewerName(name);
        stage.setReviewedAt(LocalDateTime.now());
        stage.setReviewComment(comment);
        stage.setRevision(stage.getRevision()+1);
        EntityFillUtils.fillAuditFields(stage,context,false);
        stages.updateById(stage);
        saveOpinionRecord(row,CaseRules.OPINION_RISK,comment,name,context);
        row.setCaseStatus(approved ? CaseRules.INTAKE_APPROVED : CaseRules.INTAKE_REJECTED);
        row.setCurrentStage(approved ? CaseRules.STAGE_CONTRACT : CaseRules.STAGE_INTAKE);
        if (approved && row.getReceiveDate()==null) row.setReceiveDate(LocalDate.now(ZoneId.of("Asia/Shanghai")));
        String actionCode=approved ? CaseRules.ACTION_INTAKE_APPROVE : CaseRules.ACTION_INTAKE_REJECT;
        saveAction(row,stage,new CaseLifecycleRequest.Action(row.getId(),row.getRevision(),actionCode,
                null,null,null,comment),context,approved ? "approved" : "rejected");
        notifications.complete(stage,context);
        updateCase(row,context);
        return buildDetail(row,context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseLifecycleDetailVO reviewClosure(CaseLifecycleRequest.Review request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        if (!reviewAccess.isRiskManager(context)) throw new IllegalArgumentException("仅风控主管可审核结案资料");
        if (!List.of(CaseRules.REVIEW_APPROVE,CaseRules.REVIEW_REJECT).contains(request.result()))
            throw new IllegalArgumentException("审核结果无效");
        requireStatus(row.getCaseStatus(),CaseRules.CLOSE_RISK_PENDING,"仅结案待风控审核的案件可以审核");
        boolean approved=CaseRules.REVIEW_APPROVE.equals(request.result());
        String comment=blankToNull(request.comment());
        if (!approved && comment==null) throw new IllegalArgumentException("不通过时请填写审核意见");
        if (comment==null) comment="同意";
        CaseStageInstance stage=requirePendingClosureStage(row);
        LocalDateTime reviewedAt=LocalDateTime.now();
        String reviewerName=reviewAccess.operatorName(context);
        stage.setStageStatus(approved ? "approved" : "rejected");
        stage.setReviewerUserId(context.getUserId());
        stage.setReviewerName(reviewerName);
        stage.setReviewedAt(reviewedAt);
        stage.setReviewComment(comment);
        stage.setRevision(stage.getRevision()+1);
        EntityFillUtils.fillAuditFields(stage,context,false);
        stages.updateById(stage);
        saveOpinionRecord(row,CaseRules.OPINION_RISK,comment,reviewerName,context);
        row.setCaseStatus(approved ? CaseRules.CLOSED_UNARCHIVED : CaseRules.CLOSE_REJECTED);
        row.setCurrentStage(approved ? CaseRules.STAGE_ARCHIVE : CaseRules.STAGE_CLOSING);
        if (approved) row.setCloseDate(LocalDate.now(ZoneId.of("Asia/Shanghai")));
        String actionCode=approved ? CaseRules.ACTION_CLOSURE_APPROVE : CaseRules.ACTION_CLOSURE_REJECT;
        saveAction(row,stage,new CaseLifecycleRequest.Action(row.getId(),row.getRevision(),actionCode,
                null,null,null,comment),context,approved ? "approved" : "rejected");
        int closeUpdated=jdbc.update("UPDATE case_close_application SET close_status=?,risk_reviewer_user_id=?,risk_reviewer_name=?,"
                + "risk_reviewed_at=?,risk_comment=?,closed_at=?,revision=revision+1,update_by=?,update_time=? "
                + "WHERE tenant_id=? AND case_id=? AND stage_instance_id=? AND delete_flag=0",
                approved ? CaseRules.CLOSED_UNARCHIVED : "rejected",context.getUserId(),reviewerName,reviewedAt,comment,
                approved ? reviewedAt : null,context.getUsername(),reviewedAt,row.getTenantId(),row.getId(),stage.getId());
        if (closeUpdated==0) {
            // Upgrade periods may contain a pending closing stage created before application snapshots were persisted.
            jdbc.update("INSERT INTO case_close_application (id,tenant_id,case_id,stage_instance_id,close_status,"
                    + "applicant_user_id,applicant_name,submitted_at,risk_reviewer_user_id,risk_reviewer_name,risk_reviewed_at,"
                    + "risk_comment,closed_at,revision,create_by,create_time,update_by,update_time,delete_flag) "
                    + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,0,?,?,?, ?,0)",IdWorker.getIdStr(),row.getTenantId(),row.getId(),
                    stage.getId(),approved ? CaseRules.CLOSED_UNARCHIVED : "rejected",stage.getSubmitterUserId(),
                    stage.getSubmitterName(),stage.getSubmittedAt(),context.getUserId(),reviewerName,reviewedAt,comment,
                    approved ? reviewedAt : null,context.getUsername(),stage.getSubmittedAt(),context.getUsername(),reviewedAt);
        } else if (closeUpdated!=1) {
            throw new IllegalArgumentException("结案申请记录异常，请刷新后重试");
        }
        notifications.complete(stage,context);
        updateCase(row,context);
        return buildDetail(row,context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseLifecycleDetailVO saveOpinion(CaseLifecycleRequest.OpinionSave request,RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        boolean risk=CaseRules.OPINION_RISK.equals(request.opinionType());
        if (!risk && !CaseRules.OPINION_FINANCE.equals(request.opinionType())) {
            throw new IllegalArgumentException("意见类型无效");
        }
        if (!(risk ? reviewAccess.isRiskManager(context) : reviewAccess.isFinanceManager(context))) {
            throw new IllegalArgumentException(risk ? "仅风控主管可填写风控意见" : "仅财务主管可填写财务意见");
        }
        if (!StringUtils.hasText(request.opinion())) throw new IllegalArgumentException("请填写意见");
        saveOpinionRecord(row,request.opinionType(),request.opinion().trim(),reviewAccess.operatorName(context),context);
        String actionCode=risk ? CaseRules.ACTION_RISK_OPINION_SAVE : CaseRules.ACTION_FINANCE_OPINION_SAVE;
        saveAction(row,null,new CaseLifecycleRequest.Action(row.getId(),row.getRevision(),actionCode,
                null,null,null,null),context,"completed");
        updateCase(row,context);
        return buildDetail(row,context);
    }

    /** 案件主记录已加锁，阶段审核和意见更新共用该锁保证首位审核人结束当前尝试。 */
    private CaseStageInstance requirePendingIntakeStage(CaseRecord row) {
        CaseStageInstance stage=stages.selectOne(new LambdaQueryWrapper<CaseStageInstance>()
                .eq(CaseStageInstance::getTenantId,row.getTenantId()).eq(CaseStageInstance::getCaseId,row.getId())
                .eq(CaseStageInstance::getStageCode,CaseRules.STAGE_INTAKE).eq(CaseStageInstance::getStageStatus,"pending")
                .eq(CaseStageInstance::getDeleteFlag,0).orderByDesc(CaseStageInstance::getAttemptNo).last("LIMIT 1"));
        if (stage==null) throw new IllegalArgumentException("找不到待审核的收案提交记录");
        return stage;
    }

    /** 仅最新一轮未完成的结案审核可由首位风控主管处理。 */
    private CaseStageInstance requirePendingClosureStage(CaseRecord row) {
        CaseStageInstance stage=stages.selectOne(new LambdaQueryWrapper<CaseStageInstance>()
                .eq(CaseStageInstance::getTenantId,row.getTenantId()).eq(CaseStageInstance::getCaseId,row.getId())
                .eq(CaseStageInstance::getStageCode,CaseRules.STAGE_CLOSING).eq(CaseStageInstance::getStageStatus,"pending")
                .eq(CaseStageInstance::getDeleteFlag,0).orderByDesc(CaseStageInstance::getAttemptNo).last("LIMIT 1"));
        if (stage==null) throw new IllegalArgumentException("找不到待审核的结案提交记录");
        return stage;
    }

    /** 每个案件每类意见维护一个当前值，审核通过/退回的原始意见仍保留在阶段历史中。 */
    private void saveOpinionRecord(CaseRecord row,String type,String comment,String name,RequestContext context) {
        CaseOpinion opinion=opinions.selectOne(new LambdaQueryWrapper<CaseOpinion>()
                .eq(CaseOpinion::getTenantId,row.getTenantId()).eq(CaseOpinion::getCaseId,row.getId())
                .eq(CaseOpinion::getOpinionType,type).eq(CaseOpinion::getDeleteFlag,0));
        boolean create=opinion==null;
        if (create) {
            opinion=new CaseOpinion();opinion.setId(IdWorker.getIdStr());
            opinion.setTenantId(row.getTenantId());opinion.setCaseId(row.getId());opinion.setOpinionType(type);
        }
        opinion.setOpinion(comment);opinion.setReviewerUserId(context.getUserId());
        opinion.setReviewerName(name);opinion.setReviewedAt(LocalDateTime.now());
        EntityFillUtils.fillAuditFields(opinion,context,create);
        if (create) opinions.insert(opinion); else opinions.updateById(opinion);
    }

    /** 组装页面工作台所需的阶段摘要、按钮和时间线。 */
    private CaseLifecycleDetailVO buildDetail(CaseRecord row, RequestContext context) {
        CaseLifecycleDetailVO result = new CaseLifecycleDetailVO();
        result.setCaseId(row.getId());
        result.setCaseStatus(row.getCaseStatus());
        result.setCurrentStage(normalizeStage(row));
        result.setRevision(row.getRevision());
        result.setStages(buildStages(row));
        result.setActions(canOperate(row,context) ? availableActions(row,context) : List.of());
        result.setActionRecords(actions.selectActionRecords(row.getTenantId(), row.getId()));
        boolean riskManager=reviewAccess.isRiskManager(context);
        result.setCanReviewIntake(riskManager && CaseRules.REVIEW.equals(row.getCaseStatus()));
        result.setCanReviewClosure(riskManager && CaseRules.CLOSE_RISK_PENDING.equals(row.getCaseStatus()));
        boolean readOnly=CaseRules.isReadOnlyCaseStatus(row.getCaseStatus());
        result.setCanEditRiskOpinion(riskManager && !readOnly);
        result.setCanEditFinanceOpinion(reviewAccess.isFinanceManager(context) && !readOnly);
        result.setCanEditClosureMaterials(caseFiles.canEditClosureMaterials(row,context));
        result.setLawyerInsight(row.getLawyerInsight());
        for (CaseOpinion entity:opinions.selectList(new LambdaQueryWrapper<CaseOpinion>()
                .eq(CaseOpinion::getTenantId,row.getTenantId()).eq(CaseOpinion::getCaseId,row.getId())
                .eq(CaseOpinion::getDeleteFlag,0))) {
            var opinion=new CaseLifecycleDetailVO.Opinion();opinion.setOpinion(entity.getOpinion());
            opinion.setName(entity.getReviewerName());opinion.setTime(entity.getReviewedAt());
            if (CaseRules.OPINION_RISK.equals(entity.getOpinionType())) result.setRiskOpinion(opinion);
            if (CaseRules.OPINION_FINANCE.equals(entity.getOpinionType())) result.setFinanceOpinion(opinion);
        }
        return result;
    }

    /** 每个阶段只展示最新尝试；没有历史记录时根据案件摘要提供兼容性状态。 */
    private List<CaseLifecycleDetailVO.Stage> buildStages(CaseRecord row) {
        Map<String, CaseStageInstance> latest = new HashMap<>();
        stages.selectList(new LambdaQueryWrapper<CaseStageInstance>()
                        .eq(CaseStageInstance::getTenantId, row.getTenantId())
                        .eq(CaseStageInstance::getCaseId, row.getId())
                        .eq(CaseStageInstance::getDeleteFlag, 0)
                        .orderByDesc(CaseStageInstance::getAttemptNo))
                .forEach(stage -> latest.putIfAbsent(stage.getStageCode(), stage));

        List<CaseLifecycleDetailVO.Stage> result = new ArrayList<>();
        for (String stageCode : List.of(CaseRules.STAGE_INTAKE, CaseRules.STAGE_CONTRACT,
                CaseRules.STAGE_CLOSING, CaseRules.STAGE_ARCHIVE)) {
            CaseStageInstance entity = latest.get(stageCode);
            CaseLifecycleDetailVO.Stage stage = new CaseLifecycleDetailVO.Stage();
            stage.setStageCode(stageCode);
            if (entity != null) {
                stage.setStageStatus(entity.getStageStatus());
                stage.setAttemptNo(entity.getAttemptNo());
                stage.setReviewComment(entity.getReviewComment());
                stage.setSubmittedAt(entity.getSubmittedAt());
                stage.setReviewedAt(entity.getReviewedAt());
            } else {
                stage.setStageStatus(derivedStageStatus(row, stageCode));
                stage.setAttemptNo(0);
            }
            result.add(stage);
        }
        return result;
    }

    /** 按案件摘要状态计算候选按钮，最终状态校验仍在 action 方法中执行。 */
    private List<CaseLifecycleDetailVO.ActionOption> availableActions(CaseRecord row,RequestContext context) {
        List<String> codes = new ArrayList<>();
        String status = row.getCaseStatus();
        if (CaseRules.DRAFT.equals(status) || CaseRules.INTAKE_REJECTED.equals(status)) {
            codes.add(CaseRules.ACTION_EDIT_DRAFT);
            codes.add(CaseRules.ACTION_INTAKE_COLLECT);
            codes.add(CaseRules.ACTION_INTAKE_SUBMIT);
        } else if (CaseRules.REVIEW.equals(status)) {
            codes.add(CaseRules.ACTION_INTAKE_WITHDRAW);
        } else if (CaseRules.INTAKE_APPROVED.equals(status) || CaseRules.CONTRACT_REJECTED.equals(status)
                || CaseRules.CONTRACT_CHANGING.equals(status) || CaseRules.CONTRACT_TERMINATING.equals(status)
                || CaseRules.PROCESSING.equals(status)) {
            codes.add(CaseRules.ACTION_CONTRACT_APPLY);
            codes.add(CaseRules.ACTION_LETTER_APPLY);
            codes.add(CaseRules.ACTION_CLOSURE_APPLY);
            if (CaseRules.INTAKE_APPROVED.equals(status) || CaseRules.CONTRACT_REJECTED.equals(status)) {
                codes.add(CaseRules.ACTION_CONTRACT_SUBMIT);
            }
            codes.add(CaseRules.ACTION_CASE_EXPORT);
        } else if (CaseRules.CONTRACT_PENDING.equals(status)) {
            codes.add(CaseRules.ACTION_CONTRACT_WITHDRAW);
            codes.add(CaseRules.ACTION_CASE_EXPORT);
        } else if (CaseRules.CLOSE_RISK_PENDING.equals(status)
                || CaseRules.CLOSE_FINANCE_PENDING.equals(status)) {
            codes.add(CaseRules.ACTION_CLOSURE_WITHDRAW);
            codes.add(CaseRules.ACTION_CASE_EXPORT);
        } else if (CaseRules.CONTRACT_APPROVED.equals(status) || CaseRules.CONTRACT_EFFECTIVE.equals(status)
                || CaseRules.CONTRACT_TERMINATED.equals(status) || CaseRules.CLOSE_REJECTED.equals(status)
                || CaseRules.CLOSING.equals(status)) {
            codes.add(CaseRules.ACTION_CONTRACT_APPLY);
            codes.add(CaseRules.ACTION_LETTER_APPLY);
            codes.add(CaseRules.ACTION_INVOICE_APPLY);
            codes.add(CaseRules.ACTION_RECEIPT_RECORD);
            codes.add(CaseRules.ACTION_CLOSURE_APPLY);
            codes.add(CaseRules.ACTION_CLOSURE_SUBMIT);
            codes.add(CaseRules.ACTION_CASE_EXPORT);
        } else if (CaseRules.CLOSED_UNARCHIVED.equals(status) || CaseRules.CLOSE_FINANCE_PENDING.equals(status)) {
            if (canSubmitArchive(row,context)) codes.add(CaseRules.ACTION_ARCHIVE_SUBMIT);
            codes.add(CaseRules.ACTION_CASE_EXPORT);
        } else if (CaseRules.ARCHIVE_PENDING.equals(status)) {
            if (canSubmitArchive(row,context)) codes.add(CaseRules.ACTION_ARCHIVE_SUBMIT);
            codes.add(CaseRules.ACTION_CASE_EXPORT);
        } else if (CaseRules.ARCHIVED.equals(status)) {
            codes.add(CaseRules.ACTION_CASE_EXPORT);
        }
        codes.removeAll(List.of(CaseRules.ACTION_CONTRACT_SUBMIT,CaseRules.ACTION_CONTRACT_WITHDRAW,
                CaseRules.ACTION_CONTRACT_APPLY));
        if (isContractStageStatus(status)) {
            codes.removeAll(List.of(CaseRules.ACTION_CONTRACT_APPLY,CaseRules.ACTION_LETTER_APPLY,CaseRules.ACTION_CLOSURE_APPLY));
        }
        return codes.stream().distinct().map(code -> {
            CaseLifecycleDetailVO.ActionOption option = new CaseLifecycleDetailVO.ActionOption();
            option.setActionCode(code);
            option.setTitle(CaseRules.ACTION_TITLES.get(code));
            option.setEnabled(!CaseRules.ACTION_INTAKE_SUBMIT.equals(code) || intake.isReadyForSubmission(row));
            return option;
        }).toList();
    }

    /** 归档提交只授予本案主办、协办律师或律助；管理员不隐含获得归档权限。 */
    private boolean canSubmitArchive(CaseRecord row,RequestContext context) {
        try { access.requireHandler(row,context);return true; }
        catch (RuntimeException denied) { return false; }
    }

    /** 办理人员或当前租户管理员才可看到可执行动作。 */
    private boolean canOperate(CaseRecord row, RequestContext context) {
        if (Set.of(CaseRules.DRAFT,CaseRules.INTAKE_REJECTED).contains(row.getCaseStatus())) {
            try {
                access.requireDraftHandler(row,context);
                return true;
            } catch (RuntimeException denied) {
                return false;
            }
        }
        try {
            access.requireHandler(row, context);
            return true;
        } catch (RuntimeException ignored) {
            try {
                access.requireAdministrator(context);
                return true;
            } catch (RuntimeException ignoredAdministrator) {
                return false;
            }
        }
    }

    /** 写动作前再次校验人员范围，避免绕过详情接口直接调用。 */
    private void requireOperator(CaseRecord row, RequestContext context, boolean administratorOnly) {
        if (administratorOnly) {
            access.requireAdministrator(context);
            return;
        }
        if (!canOperate(row, context)) {
            throw new IllegalArgumentException("仅案件办理人员或管理员可执行此动作");
        }
    }

    /** 服务端状态机校验；按钮列表只负责展示，不能作为安全边界。 */
    private void validateAction(CaseRecord row, String actionCode) {
        String status = row.getCaseStatus();
        if (CaseRules.ACTION_EDIT_DRAFT.equals(actionCode) || CaseRules.ACTION_INTAKE_COLLECT.equals(actionCode)) {
            if (!CaseRules.DRAFT.equals(status) && !CaseRules.INTAKE_REJECTED.equals(status)) {
                throw new IllegalArgumentException("仅草稿或风控退回案件可以编辑或收案");
            }
        } else if (CaseRules.ACTION_INTAKE_SUBMIT.equals(actionCode)) {
            if (!CaseRules.DRAFT.equals(status) && !CaseRules.INTAKE_REJECTED.equals(status)) {
                throw new IllegalArgumentException("仅草稿或风控退回案件可以提交风控审核");
            }
            intake.requireReadyForSubmission(row);
        } else if (CaseRules.ACTION_INTAKE_WITHDRAW.equals(actionCode)) {
            requireStatus(status, CaseRules.REVIEW, "仅成案审核中的案件可以撤销");
        } else if (CaseRules.ACTION_CONTRACT_SUBMIT.equals(actionCode)) {
            if (!(CaseRules.INTAKE_APPROVED.equals(status) || CaseRules.CONTRACT_REJECTED.equals(status))) {
                throw new IllegalArgumentException("案件当前不能提交合同审核");
            }
            if (contracts.selectCount(new LambdaQueryWrapper<CaseContract>()
                    .eq(CaseContract::getTenantId, row.getTenantId())
                    .eq(CaseContract::getCaseId, row.getId())
                    .eq(CaseContract::getDeleteFlag, 0)) == 0) {
                throw new IllegalArgumentException("请至少保存一份合同后再提交");
            }
        } else if (CaseRules.ACTION_CONTRACT_WITHDRAW.equals(actionCode)) {
            requireStatus(status, CaseRules.CONTRACT_PENDING, "仅合同审核中的案件可以撤销");
        } else if (CaseRules.ACTION_CONTRACT_APPLY.equals(actionCode)
                || CaseRules.ACTION_LETTER_APPLY.equals(actionCode)) {
            if (!(CaseRules.INTAKE_APPROVED.equals(status) || CaseRules.CONTRACT_APPROVED.equals(status)
                    || CaseRules.CONTRACT_REJECTED.equals(status) || CaseRules.CONTRACT_EFFECTIVE.equals(status)
                    || CaseRules.CONTRACT_TERMINATED.equals(status) || CaseRules.PROCESSING.equals(status))) {
                throw new IllegalArgumentException("案件当前不能申请合同或函件");
            }
        } else if (CaseRules.ACTION_CLOSURE_APPLY.equals(actionCode)) {
            if (!(CaseRules.INTAKE_APPROVED.equals(status) || CaseRules.CONTRACT_REJECTED.equals(status)
                    || CaseRules.CONTRACT_APPROVED.equals(status) || CaseRules.CONTRACT_EFFECTIVE.equals(status)
                    || CaseRules.CONTRACT_TERMINATED.equals(status) || CaseRules.CLOSE_REJECTED.equals(status)
                    || CaseRules.PROCESSING.equals(status) || CaseRules.CLOSING.equals(status))) {
                throw new IllegalArgumentException("案件当前不能申请结案");
            }
        } else if (CaseRules.ACTION_INVOICE_APPLY.equals(actionCode)
                || CaseRules.ACTION_RECEIPT_RECORD.equals(actionCode)) {
            if (!(CaseRules.CONTRACT_APPROVED.equals(status) || CaseRules.CONTRACT_EFFECTIVE.equals(status)
                    || CaseRules.CONTRACT_TERMINATED.equals(status) || CaseRules.CLOSING.equals(status)
                    || CaseRules.CLOSE_REJECTED.equals(status))) {
                throw new IllegalArgumentException("案件当前不能办理财务操作");
            }
        } else if (CaseRules.ACTION_CLOSURE_SUBMIT.equals(actionCode)) {
            if (!(CaseRules.CONTRACT_APPROVED.equals(status) || CaseRules.CONTRACT_EFFECTIVE.equals(status)
                    || CaseRules.CONTRACT_TERMINATED.equals(status) || CaseRules.PROCESSING.equals(status)
                    || CaseRules.CLOSE_REJECTED.equals(status) || CaseRules.CLOSING.equals(status))) {
                throw new IllegalArgumentException("案件当前不能提交结案审核");
            }
            validateRequiredContracts(row);
        } else if (CaseRules.ACTION_CLOSURE_WITHDRAW.equals(actionCode)) {
            if (!(CaseRules.CLOSE_RISK_PENDING.equals(status) || CaseRules.CLOSE_FINANCE_PENDING.equals(status))) {
                throw new IllegalArgumentException("仅结案审核中的案件可以撤销");
            }
        } else if (CaseRules.ACTION_ARCHIVE_SUBMIT.equals(actionCode)) {
            requireStatus(status, CaseRules.CLOSED_UNARCHIVED, "仅已结案未归档案件可以提交归档");
        } else if (CaseRules.ACTION_CASE_CANCEL.equals(actionCode)) {
            if (CaseRules.CANCELED.equals(status) || CaseRules.ARCHIVED.equals(status)) {
                throw new IllegalArgumentException("案件当前不能作废");
            }
        }
    }

    /** 结案前必须没有仍待生效的必需合同。 */
    private void validateRequiredContracts(CaseRecord row) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM case_contract WHERE tenant_id=? AND case_id=? "
                + "AND delete_flag=0 AND required_flag=1 AND contract_status NOT IN ('effective','terminated')",
                Integer.class, row.getTenantId(), row.getId());
        if (count != null && count > 0) {
            throw new IllegalArgumentException("仍有必需合同未生效或解除");
        }
    }

    private void requireStatus(String actual, String expected, String message) {
        if (!Objects.equals(actual, expected)) {
            throw new IllegalArgumentException(message);
        }
    }

    private String stageForSubmission(String actionCode) {
        if (CaseRules.ACTION_INTAKE_SUBMIT.equals(actionCode)) return CaseRules.STAGE_INTAKE;
        if (CaseRules.ACTION_CONTRACT_SUBMIT.equals(actionCode)) return CaseRules.STAGE_CONTRACT;
        if (CaseRules.ACTION_CLOSURE_SUBMIT.equals(actionCode)) return CaseRules.STAGE_CLOSING;
        return CaseRules.STAGE_ARCHIVE;
    }

    private String stageForWithdrawal(String actionCode) {
        if (CaseRules.ACTION_INTAKE_WITHDRAW.equals(actionCode)) return CaseRules.STAGE_INTAKE;
        if (CaseRules.ACTION_CONTRACT_WITHDRAW.equals(actionCode)) return CaseRules.STAGE_CONTRACT;
        return CaseRules.STAGE_CLOSING;
    }

    /** 在案件行已锁定的事务内追加新的阶段尝试，保留历史尝试。 */
    private CaseStageInstance createPendingStage(CaseRecord row, String stageCode, RequestContext context) {
        return createStage(row,stageCode,"pending",context,false);
    }

    /** 直接归档不创建审批待办，但保留已完成的归档阶段审计。 */
    private CaseStageInstance createArchiveStage(CaseRecord row,RequestContext context) {
        if (CaseRules.ARCHIVE_PENDING.equals(row.getCaseStatus())) {
            CaseStageInstance pending=stages.selectOne(new LambdaQueryWrapper<CaseStageInstance>()
                    .eq(CaseStageInstance::getTenantId,row.getTenantId()).eq(CaseStageInstance::getCaseId,row.getId())
                    .eq(CaseStageInstance::getStageCode,CaseRules.STAGE_ARCHIVE).eq(CaseStageInstance::getStageStatus,"pending")
                    .eq(CaseStageInstance::getDeleteFlag,0).orderByDesc(CaseStageInstance::getAttemptNo).last("LIMIT 1"));
            if (pending!=null) {
                pending.setStageStatus("approved");
                pending.setReviewedAt(LocalDateTime.now());
                pending.setReviewComment("办理人员确认归档，旧待审核状态已直接完成");
                pending.setRevision(pending.getRevision()+1);
                EntityFillUtils.fillAuditFields(pending,context,false);
                stages.updateById(pending);
                return pending;
            }
        }
        return createStage(row,CaseRules.STAGE_ARCHIVE,"approved",context,true);
    }

    private CaseStageInstance createStage(CaseRecord row,String stageCode,String stageStatus,RequestContext context,boolean completed) {
        Integer maxAttempt = stages.selectList(new LambdaQueryWrapper<CaseStageInstance>()
                        .select(CaseStageInstance::getAttemptNo)
                        .eq(CaseStageInstance::getTenantId, row.getTenantId())
                        .eq(CaseStageInstance::getCaseId, row.getId())
                        .eq(CaseStageInstance::getStageCode, stageCode)
                        .eq(CaseStageInstance::getDeleteFlag, 0)
                        .orderByDesc(CaseStageInstance::getAttemptNo)
                        .last("LIMIT 1"))
                .stream().map(CaseStageInstance::getAttemptNo).findFirst().orElse(0);
        CaseStageInstance stage = new CaseStageInstance();
        stage.setId(IdWorker.getIdStr());
        stage.setTenantId(row.getTenantId());
        stage.setCaseId(row.getId());
        stage.setStageCode(stageCode);
        stage.setAttemptNo(maxAttempt + 1);
        stage.setStageStatus(stageStatus);
        stage.setSubmitterUserId(context.getUserId());
        stage.setSubmitterName(context.getUsername());
        LocalDateTime submittedAt=LocalDateTime.now();
        stage.setSubmittedAt(submittedAt);
        if (completed) {
            stage.setReviewedAt(submittedAt);
            stage.setReviewComment("办理人员提交归档，归档阶段直接完成");
        }
        stage.setRevision(0L);
        EntityFillUtils.fillAuditFields(stage, context, true);
        stages.insert(stage);
        return stage;
    }

    /** 保存已通过结案审核的本轮申请快照，财务审核字段继续兼容历史记录但不再参与新流程。 */
    private void saveClosureApplication(CaseRecord row,CaseStageInstance stage,RequestContext context) {
        LocalDateTime submittedAt=stage.getSubmittedAt();
        jdbc.update("INSERT INTO case_close_application (id,tenant_id,case_id,stage_instance_id,close_status,"
                + "applicant_user_id,applicant_name,submitted_at,revision,create_by,create_time,update_by,update_time,delete_flag) "
                + "VALUES (?,?,?,?,?,?,?,?,0,?,?,?, ?,0)",IdWorker.getIdStr(),row.getTenantId(),row.getId(),stage.getId(),
                "risk_pending",context.getUserId(),reviewAccess.operatorName(context),submittedAt,
                context.getUsername(),submittedAt,context.getUsername(),submittedAt);
    }

    /** 归档由本案办理人直接完成，记录提交人和完成时间，不创建审核人或待审批状态。 */
    private void saveArchiveRecord(CaseRecord row,CaseStageInstance stage,RequestContext context) {
        LocalDateTime archivedAt=stage.getReviewedAt()==null ? stage.getSubmittedAt() : stage.getReviewedAt();
        int updated=jdbc.update("UPDATE case_archive_record SET archive_status='archived',stage_instance_id=?,archived_at=?,"
                + "revision=revision+1,update_by=?,update_time=? WHERE tenant_id=? AND case_id=? AND delete_flag=0 AND archive_status='pending'",
                stage.getId(),archivedAt,context.getUsername(),archivedAt,row.getTenantId(),row.getId());
        if (updated==1) return;
        if (updated>1) throw new IllegalArgumentException("案件存在多条待归档记录，请联系管理员处理");
        jdbc.update("INSERT INTO case_archive_record (id,tenant_id,case_id,stage_instance_id,archive_status,"
                + "submitter_user_id,submitter_name,submitted_at,archived_at,revision,create_by,create_time,update_by,update_time,delete_flag) "
                + "VALUES (?,?,?,?,?,?,?,?,?,0,?,?,?, ?,0)",IdWorker.getIdStr(),row.getTenantId(),row.getId(),stage.getId(),
                "archived",context.getUserId(),reviewAccess.operatorName(context),archivedAt,archivedAt,
                context.getUsername(),archivedAt,context.getUsername(),archivedAt);
    }

    /** 只允许撤回当前待审尝试，不修改已经审核完成的历史。 */
    private CaseStageInstance withdrawLatestStage(CaseRecord row, String stageCode, RequestContext context) {
        CaseStageInstance stage = stages.selectOne(new LambdaQueryWrapper<CaseStageInstance>()
                .eq(CaseStageInstance::getTenantId, row.getTenantId())
                .eq(CaseStageInstance::getCaseId, row.getId())
                .eq(CaseStageInstance::getStageCode, stageCode)
                .eq(CaseStageInstance::getStageStatus, "pending")
                .eq(CaseStageInstance::getDeleteFlag, 0)
                .orderByDesc(CaseStageInstance::getAttemptNo)
                .last("LIMIT 1"));
        if (stage == null) throw new IllegalArgumentException("找不到可撤销的阶段审核");
        stage.setStageStatus("withdrawn");
        stage.setWithdrawnBy(context.getUserId());
        stage.setWithdrawnAt(LocalDateTime.now());
        stage.setRevision(stage.getRevision() + 1);
        EntityFillUtils.fillAuditFields(stage, context, false);
        stages.updateById(stage);
        return stage;
    }

    /** 将提交动作映射到案件摘要状态和当前阶段。 */
    private void applySubmission(CaseRecord row, String actionCode) {
        if (CaseRules.ACTION_INTAKE_SUBMIT.equals(actionCode)) {
            row.setCaseStatus(CaseRules.REVIEW);
            row.setCurrentStage(CaseRules.STAGE_INTAKE);
        } else if (CaseRules.ACTION_CONTRACT_SUBMIT.equals(actionCode)) {
            row.setCaseStatus(CaseRules.CONTRACT_PENDING);
            row.setCurrentStage(CaseRules.STAGE_CONTRACT);
        } else if (CaseRules.ACTION_CLOSURE_SUBMIT.equals(actionCode)) {
            row.setCaseStatus(CaseRules.CLOSE_RISK_PENDING);
            row.setCurrentStage(CaseRules.STAGE_CLOSING);
        } else {
            row.setCaseStatus(CaseRules.ARCHIVED);
            row.setCurrentStage(CaseRules.STAGE_ARCHIVE);
        }
    }

    /** 撤回后回到对应阶段的可办理摘要状态。 */
    private void applyWithdrawal(CaseRecord row, String actionCode) {
        if (CaseRules.ACTION_INTAKE_WITHDRAW.equals(actionCode)) {
            row.setCaseStatus(CaseRules.DRAFT);
            row.setCurrentStage(CaseRules.STAGE_INTAKE);
        } else if (CaseRules.ACTION_CONTRACT_WITHDRAW.equals(actionCode)) {
            row.setCaseStatus(CaseRules.INTAKE_APPROVED);
            row.setCurrentStage(CaseRules.STAGE_CONTRACT);
        } else {
            row.setCaseStatus(CaseRules.CONTRACT_EFFECTIVE);
            row.setCurrentStage(CaseRules.STAGE_CLOSING);
        }
    }

    /** 使用 revision 条件更新案件摘要，防止并发动作覆盖。 */
    private void updateCase(CaseRecord row, RequestContext context) {
        long previous = row.getRevision();
        row.setRevision(previous + 1);
        EntityFillUtils.fillAuditFields(row, context, false);
        int updated = records.update(null, new LambdaUpdateWrapper<CaseRecord>()
                .eq(CaseRecord::getId, row.getId())
                .eq(CaseRecord::getTenantId, row.getTenantId())
                .eq(CaseRecord::getRevision, previous)
                .eq(CaseRecord::getDeleteFlag, 0)
                .set(CaseRecord::getCaseStatus, row.getCaseStatus())
                .set(CaseRecord::getCurrentStage, row.getCurrentStage())
                .set(CaseRecord::getReceiveDate, row.getReceiveDate())
                .set(CaseRecord::getCloseDate,row.getCloseDate())
                .set(CaseRecord::getLawyerInsight, row.getLawyerInsight())
                .set(CaseRecord::getRevision, row.getRevision())
                .set(CaseRecord::getUpdateBy, context.getUsername())
                .set(CaseRecord::getUpdateTime, row.getUpdateTime()));
        if (updated != 1) throw new IllegalArgumentException("案件已更新，请刷新后重试");
    }

    /** 追加按钮动作审计；幂等键由数据库唯一索引兜底。 */
    private void saveAction(CaseRecord row, CaseStageInstance stage,
                            CaseLifecycleRequest.Action request, RequestContext context, String status) {
        CaseBusinessAction action = new CaseBusinessAction();
        action.setId(IdWorker.getIdStr());
        action.setTenantId(row.getTenantId());
        action.setCaseId(row.getId());
        action.setStageInstanceId(stage == null ? null : stage.getId());
        action.setStageCode(stage == null ? stageForAction(request.actionCode(), row) : stage.getStageCode());
        action.setActionCode(request.actionCode());
        action.setActionStatus(status);
        action.setRelatedType(request.relatedType());
        action.setRelatedId(request.relatedId());
        action.setIdempotencyKey(blankToNull(request.idempotencyKey()));
        action.setOperatorUserId(context.getUserId());
        action.setOperatorName(context.getUsername());
        action.setOperatedAt(LocalDateTime.now());
        action.setRemark(blankToNull(request.remark()));
        EntityFillUtils.fillAuditFields(action, context, true);
        actions.insert(action);
    }

    private CaseBusinessAction findIdempotent(CaseRecord row, String idempotencyKey) {
        if (!StringUtils.hasText(idempotencyKey)) return null;
        return actions.selectOne(new LambdaQueryWrapper<CaseBusinessAction>()
                .eq(CaseBusinessAction::getTenantId, row.getTenantId())
                .eq(CaseBusinessAction::getCaseId, row.getId())
                .eq(CaseBusinessAction::getIdempotencyKey, idempotencyKey.trim())
                .eq(CaseBusinessAction::getDeleteFlag, 0)
                .last("LIMIT 1"));
    }

    /** 子业务按钮归属固定阶段，不能依赖旧数据的 current_stage 值。 */
    private String stageForAction(String actionCode, CaseRecord row) {
        if (CaseRules.ACTION_INTAKE_SUBMIT.equals(actionCode)
                || CaseRules.ACTION_INTAKE_WITHDRAW.equals(actionCode)
                || CaseRules.ACTION_INTAKE_APPROVE.equals(actionCode)
                || CaseRules.ACTION_INTAKE_REJECT.equals(actionCode)
                || CaseRules.ACTION_RISK_OPINION_SAVE.equals(actionCode)
                || CaseRules.ACTION_FINANCE_OPINION_SAVE.equals(actionCode)
                || CaseRules.ACTION_EDIT_DRAFT.equals(actionCode)
                || CaseRules.ACTION_INTAKE_COLLECT.equals(actionCode)) {
            return CaseRules.STAGE_INTAKE;
        }
        if (CaseRules.ACTION_CONTRACT_APPLY.equals(actionCode)
                || CaseRules.ACTION_CONTRACT_SUBMIT.equals(actionCode)
                || CaseRules.ACTION_CONTRACT_WITHDRAW.equals(actionCode)
                || CaseRules.ACTION_LETTER_APPLY.equals(actionCode)) {
            return CaseRules.STAGE_CONTRACT;
        }
        if (CaseRules.ACTION_CLOSURE_APPLY.equals(actionCode)
                || CaseRules.ACTION_INVOICE_APPLY.equals(actionCode)
                || CaseRules.ACTION_RECEIPT_RECORD.equals(actionCode)
                || CaseRules.ACTION_CLOSURE_SUBMIT.equals(actionCode)
                || CaseRules.ACTION_CLOSURE_APPROVE.equals(actionCode)
                || CaseRules.ACTION_CLOSURE_REJECT.equals(actionCode)
                || CaseRules.ACTION_CLOSURE_WITHDRAW.equals(actionCode)) {
            return CaseRules.STAGE_CLOSING;
        }
        if (CaseRules.ACTION_ARCHIVE_SUBMIT.equals(actionCode)) return CaseRules.STAGE_ARCHIVE;
        return normalizeStage(row);
    }

    /** 为升级前没有阶段实例的案件提供只读兼容映射。 */
    private String derivedStageStatus(CaseRecord row, String stageCode) {
        return com.lawoffice.casefile.constant.CaseStageStatuses.derive(row.getCaseStatus(),stageCode,row.getCurrentStage());
    }
    /** 将旧版 processing/closing 等摘要状态归一为四阶段编码。 */
    private String normalizeStage(CaseRecord row) {
        if (Set.of(CaseRules.CLOSE_FINANCE_PENDING,CaseRules.CLOSED_UNARCHIVED,CaseRules.ARCHIVE_PENDING,CaseRules.ARCHIVED).contains(row.getCaseStatus()))
            return CaseRules.STAGE_ARCHIVE;
        String stage = row.getCurrentStage();
        if (CaseRules.STAGES.contains(stage)) return stage;
        String status = row.getCaseStatus();
        if (CaseRules.DRAFT.equals(status) || CaseRules.REVIEW.equals(status)
                || CaseRules.INTAKE_APPROVED.equals(status) || CaseRules.INTAKE_REJECTED.equals(status)) {
            return CaseRules.STAGE_INTAKE;
        }
        if (CaseRules.CONTRACT_PENDING.equals(status) || CaseRules.CONTRACT_APPROVED.equals(status)
                || CaseRules.CONTRACT_REJECTED.equals(status) || CaseRules.CONTRACT_CHANGING.equals(status)
                || CaseRules.CONTRACT_TERMINATING.equals(status) || CaseRules.CONTRACT_EFFECTIVE.equals(status)
                || CaseRules.CONTRACT_TERMINATED.equals(status) || CaseRules.PROCESSING.equals(status)) {
            return CaseRules.STAGE_CONTRACT;
        }
        if (CaseRules.CLOSE_RISK_PENDING.equals(status) || CaseRules.CLOSE_FINANCE_PENDING.equals(status)
                || CaseRules.CLOSE_REJECTED.equals(status) || CaseRules.CLOSED_UNARCHIVED.equals(status)
                || CaseRules.CLOSING.equals(status)) return CaseRules.STAGE_CLOSING;
        return CaseRules.STAGE_ARCHIVE;
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private boolean isContractStageStatus(String status) {
        return Set.of(CaseRules.INTAKE_APPROVED,CaseRules.CONTRACT_PENDING,CaseRules.CONTRACT_REJECTED,
                CaseRules.CONTRACT_CHANGING,CaseRules.CONTRACT_TERMINATING).contains(status);
    }
}
