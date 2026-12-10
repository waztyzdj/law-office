package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseChangeRecord;
import com.lawoffice.casefile.entity.CaseIntakeClient;
import com.lawoffice.casefile.entity.CaseIntakeFee;
import com.lawoffice.casefile.entity.CaseIntakeInfo;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseChangeRecordMapper;
import com.lawoffice.casefile.mapper.CaseIntakeClientMapper;
import com.lawoffice.casefile.mapper.CaseIntakeFeeMapper;
import com.lawoffice.casefile.mapper.CaseIntakeInfoMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.req.CaseIntakeRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseIntakeService;
import com.lawoffice.casefile.service.ICaseRelations;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.vo.CaseIntakeDetailVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.util.EntityFillUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class CaseIntakeServiceImpl implements ICaseIntakeService {
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {};
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999.99");

    private final ICaseAccessService access;
    private final ICaseRelations relations;
    private final CaseRecordMapper records;
    private final CaseIntakeInfoMapper intakeInfos;
    private final CaseIntakeClientMapper intakeClients;
    private final CaseIntakeFeeMapper intakeFees;
    private final CaseChangeRecordMapper changes;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final ICaseReviewAccessService operators;

    @Override
    @Transactional(readOnly=true)
    public CaseIntakeDetailVO detail(String caseId, RequestContext context) {
        CaseRecord row=access.require(caseId,context,false,null);
        return buildDetail(row);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseIntakeDetailVO save(CaseIntakeRequest.Save request, RequestContext context) {
        CaseRecord row=access.require(request.caseId(),context,true,request.revision());
        if (!Set.of(CaseRules.DRAFT,CaseRules.INTAKE_REJECTED).contains(row.getCaseStatus())) {
            throw new IllegalArgumentException("仅草稿或风控退回案件可以保存收案资料");
        }
        access.requireDraftHandler(row,context);
        relations.requireSubmittable(row);
        validateRequest(request);

        String clientName=requireEntrustingParty(row,request.clientInfo().clientPartyId());
        saveInfo(request,context,row);
        saveClient(request,context,row,clientName);
        saveFee(request,context,row);

        int updated=records.update(null,new LambdaUpdateWrapper<CaseRecord>()
                .eq(CaseRecord::getId,row.getId())
                .eq(CaseRecord::getTenantId,row.getTenantId())
                .eq(CaseRecord::getRevision,row.getRevision())
                .eq(CaseRecord::getCaseStatus,row.getCaseStatus())
                .eq(CaseRecord::getDeleteFlag,0)
                .set(CaseRecord::getRevision,row.getRevision()+1)
                .set(CaseRecord::getUpdateBy,context.getUsername())
                .set(CaseRecord::getUpdateTime,LocalDateTime.now()));
        if (updated!=1) throw new IllegalArgumentException("案件已更新或状态已变化，请刷新后重试");

        CaseRecord after=access.require(row.getId(),context,false,null);
        CaseIntakeDetailVO saved=buildDetail(after);
        recordSave(row,after,context);
        return saved;
    }

    @Override
    @Transactional(readOnly=true)
    public boolean isReadyForSubmission(CaseRecord row) {
        try {
            requireReadyForSubmission(row);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    @Override
    @Transactional(readOnly=true)
    public void requireReadyForSubmission(CaseRecord row) {
        CaseIntakeInfo info=intakeInfos.selectOne(new LambdaQueryWrapper<CaseIntakeInfo>()
                .eq(CaseIntakeInfo::getTenantId,row.getTenantId()).eq(CaseIntakeInfo::getCaseId,row.getId())
                .eq(CaseIntakeInfo::getDeleteFlag,0));
        CaseIntakeClient client=intakeClients.selectOne(new LambdaQueryWrapper<CaseIntakeClient>()
                .eq(CaseIntakeClient::getTenantId,row.getTenantId()).eq(CaseIntakeClient::getCaseId,row.getId())
                .eq(CaseIntakeClient::getDeleteFlag,0));
        CaseIntakeFee fee=intakeFees.selectOne(new LambdaQueryWrapper<CaseIntakeFee>()
                .eq(CaseIntakeFee::getTenantId,row.getTenantId()).eq(CaseIntakeFee::getCaseId,row.getId())
                .eq(CaseIntakeFee::getDeleteFlag,0));
        if (info==null || client==null || fee==null) {
            throw new IllegalArgumentException("请先保存完整收案资料，再提交成案审核");
        }
        validateRequest(new CaseIntakeRequest.Save(row.getId(),row.getRevision(),
                new CaseIntakeRequest.CaseInfo(readStages(info.getLitigationStagesJson()),info.getLegalAid(),
                        info.getOverseasLegalService(),info.getCourtName(),info.getCaseDescription(),info.getOverseasCountries()),
                new CaseIntakeRequest.ClientInfo(client.getClientPartyId(),client.getPhone(),client.getEmail(),client.getAddress()),
                new CaseIntakeRequest.FeeInfo(fee.getFeeMethod(),fee.getTargetAmount(),fee.getCumulativeReceivable(),fee.getSupplement())));
        // 草稿编辑可以替换当事人和办理人员，不能沿用收案保存时的校验结果。
        requireEntrustingParty(row,client.getClientPartyId());
        relations.requireSubmittable(row);
    }

    /** 阶段和金额用稳定枚举/精度约束校验，避免仅依赖前端控件。 */
    private void validateRequest(CaseIntakeRequest.Save request) {
        var info=request.caseInfo();
        if (info.litigationStages()==null || info.litigationStages().isEmpty()
                || !CaseRules.INTAKE_STAGES.containsAll(info.litigationStages())) {
            throw new IllegalArgumentException("至少选择一个有效委托阶段");
        }
        if (new HashSet<>(info.litigationStages()).size()!=info.litigationStages().size()) {
            throw new IllegalArgumentException("委托阶段不能重复");
        }
        if (info.overseasLegalService()==null) throw new IllegalArgumentException("请选择是否为涉外法律服务");
        if (info.overseasCountries()!=null && info.overseasCountries().length()>500)
            throw new IllegalArgumentException("涉外国家或地区最多500个字符");
        if (!StringUtils.hasText(info.courtName()) || !StringUtils.hasText(info.caseDescription())
                || !StringUtils.hasText(request.clientInfo().clientPartyId())
                || !StringUtils.hasText(request.clientInfo().phone())) {
            throw new IllegalArgumentException("请完善审理法院、案件陈述及客户联系方式");
        }
        if (request.feeInfo().feeMethod()==null || !CaseRules.FEE_METHODS.contains(request.feeInfo().feeMethod())) {
            throw new IllegalArgumentException("收费方式无效");
        }
        validateAmount(request.feeInfo().targetAmount(),"标的金额");
        validateAmount(request.feeInfo().cumulativeReceivable(),"累计应收金额");
    }

    /** 金额必须能无损落入 decimal(15,2)，并禁止负数。 */
    private void validateAmount(BigDecimal amount,String label) {
        if (amount==null || amount.signum()<0 || amount.compareTo(MAX_AMOUNT)>0
                || amount.scale()>2) throw new IllegalArgumentException(label+"必须为0至9999999999999.99之间、最多两位小数的金额");
    }

    /** 客户选项仅允许从本案当前有效的委托人中选取，并保存名称快照。 */
    private String requireEntrustingParty(CaseRecord row,String partyId) {
        List<String> names=jdbc.query("""
                SELECT p.party_name FROM case_party_relation r
                JOIN case_party p ON p.id=r.party_id AND p.tenant_id=r.tenant_id AND p.case_id=r.case_id
                WHERE r.tenant_id=? AND r.case_id=? AND r.party_id=? AND r.relation_type='entrusting'
                  AND r.delete_flag=0 AND p.delete_flag=0
                """,(rs,n)->rs.getString(1),row.getTenantId(),row.getId(),partyId);
        if (names.isEmpty() || !StringUtils.hasText(names.get(0))) {
            throw new IllegalArgumentException("客户名称必须选择本案委托人");
        }
        return names.get(0);
    }

    /** 同一案件只保留一份有效收案信息，所有资料与案件状态在同一事务提交。 */
    private void saveInfo(CaseIntakeRequest.Save request,RequestContext context,CaseRecord row) {
        var input=request.caseInfo();
        CaseIntakeInfo entity=intakeInfos.selectOne(new LambdaQueryWrapper<CaseIntakeInfo>()
                .eq(CaseIntakeInfo::getTenantId,row.getTenantId()).eq(CaseIntakeInfo::getCaseId,row.getId())
                .eq(CaseIntakeInfo::getDeleteFlag,0));
        boolean create=entity==null;
        if (create) {
            entity=new CaseIntakeInfo(); entity.setId(IdWorker.getIdStr());
            entity.setTenantId(row.getTenantId());entity.setCaseId(row.getId());
        }
        entity.setLitigationStagesJson(writeJson(input.litigationStages()));
        entity.setLegalAid(input.legalAid());
        entity.setOverseasLegalService(input.overseasLegalService());
        entity.setOverseasCountries(Boolean.TRUE.equals(input.overseasLegalService()) ? blankToNull(input.overseasCountries()) : null);
        entity.setCourtName(input.courtName().trim());
        entity.setCaseDescription(input.caseDescription().trim());
        EntityFillUtils.fillAuditFields(entity,context,create);
        if (create) intakeInfos.insert(entity); else intakeInfos.updateById(entity);
    }

    /** 客户名称由委托人查询结果生成，客户端只提交主体ID和联系方式。 */
    private void saveClient(CaseIntakeRequest.Save request,RequestContext context,CaseRecord row,String name) {
        var input=request.clientInfo();
        CaseIntakeClient entity=intakeClients.selectOne(new LambdaQueryWrapper<CaseIntakeClient>()
                .eq(CaseIntakeClient::getTenantId,row.getTenantId()).eq(CaseIntakeClient::getCaseId,row.getId())
                .eq(CaseIntakeClient::getDeleteFlag,0));
        boolean create=entity==null;
        if (create) {
            entity=new CaseIntakeClient();entity.setId(IdWorker.getIdStr());
            entity.setTenantId(row.getTenantId());entity.setCaseId(row.getId());
        }
        entity.setClientPartyId(input.clientPartyId());entity.setClientNameSnapshot(name);
        entity.setPhone(input.phone().trim());entity.setEmail(blankToNull(input.email()));
        entity.setAddress(blankToNull(input.address()));EntityFillUtils.fillAuditFields(entity,context,create);
        if(create) intakeClients.insert(entity); else intakeClients.updateById(entity);
    }

    /** 收费信息是收案约定，独立于后续实际收款和开票记录保存。 */
    private void saveFee(CaseIntakeRequest.Save request,RequestContext context,CaseRecord row) {
        var input=request.feeInfo();
        CaseIntakeFee entity=intakeFees.selectOne(new LambdaQueryWrapper<CaseIntakeFee>()
                .eq(CaseIntakeFee::getTenantId,row.getTenantId()).eq(CaseIntakeFee::getCaseId,row.getId())
                .eq(CaseIntakeFee::getDeleteFlag,0));
        boolean create=entity==null;
        if(create) {
            entity=new CaseIntakeFee();entity.setId(IdWorker.getIdStr());
            entity.setTenantId(row.getTenantId());entity.setCaseId(row.getId());
        }
        entity.setFeeMethod(input.feeMethod());entity.setTargetAmount(input.targetAmount());
        entity.setCumulativeReceivable(input.cumulativeReceivable());entity.setSupplement(blankToNull(input.supplement()));
        EntityFillUtils.fillAuditFields(entity,context,create);
        if(create) intakeFees.insert(entity); else intakeFees.updateById(entity);
    }

    /** 查询只在案件权限通过后执行，三组资料和客户选项均限制到同租户同案件。 */
    private CaseIntakeDetailVO buildDetail(CaseRecord row) {
        CaseIntakeDetailVO result=new CaseIntakeDetailVO();
        result.setCaseId(row.getId());result.setCaseNo(row.getCaseNo());
        result.setCaseStatus(row.getCaseStatus());result.setRevision(row.getRevision());
        var emptyCaseInfo=new CaseIntakeDetailVO.CaseInfo();
        emptyCaseInfo.setLitigationStages(List.of());
        result.setCaseInfo(emptyCaseInfo);
        result.setClientInfo(new CaseIntakeDetailVO.ClientInfo());
        result.setFeeInfo(new CaseIntakeDetailVO.FeeInfo());
        result.setEntrustingParties(List.of());
        CaseIntakeInfo info=intakeInfos.selectOne(new LambdaQueryWrapper<CaseIntakeInfo>()
                .eq(CaseIntakeInfo::getTenantId,row.getTenantId()).eq(CaseIntakeInfo::getCaseId,row.getId())
                .eq(CaseIntakeInfo::getDeleteFlag,0));
        if(info!=null) {
            result.setReceivedAt(info.getCreateTime());
            var value=new CaseIntakeDetailVO.CaseInfo();
            value.setLitigationStages(readStages(info.getLitigationStagesJson()));value.setLegalAid(info.getLegalAid());
            value.setOverseasLegalService(info.getOverseasLegalService());value.setCourtName(info.getCourtName());
            value.setOverseasCountries(info.getOverseasCountries());
            value.setCaseDescription(info.getCaseDescription());result.setCaseInfo(value);
        }
        CaseIntakeClient client=intakeClients.selectOne(new LambdaQueryWrapper<CaseIntakeClient>()
                .eq(CaseIntakeClient::getTenantId,row.getTenantId()).eq(CaseIntakeClient::getCaseId,row.getId())
                .eq(CaseIntakeClient::getDeleteFlag,0));
        if(client!=null) {
            var value=new CaseIntakeDetailVO.ClientInfo();value.setClientPartyId(client.getClientPartyId());
            value.setClientName(client.getClientNameSnapshot());value.setPhone(client.getPhone());
            value.setEmail(client.getEmail());value.setAddress(client.getAddress());result.setClientInfo(value);
        }
        CaseIntakeFee fee=intakeFees.selectOne(new LambdaQueryWrapper<CaseIntakeFee>()
                .eq(CaseIntakeFee::getTenantId,row.getTenantId()).eq(CaseIntakeFee::getCaseId,row.getId())
                .eq(CaseIntakeFee::getDeleteFlag,0));
        if(fee!=null) {
            var value=new CaseIntakeDetailVO.FeeInfo();value.setFeeMethod(fee.getFeeMethod());
            value.setTargetAmount(fee.getTargetAmount());value.setCumulativeReceivable(fee.getCumulativeReceivable());
            value.setSupplement(fee.getSupplement());result.setFeeInfo(value);
        }
        result.setEntrustingParties(jdbc.query("""
                SELECT p.id,p.party_name FROM case_party_relation r
                JOIN case_party p ON p.id=r.party_id AND p.tenant_id=r.tenant_id AND p.case_id=r.case_id
                WHERE r.tenant_id=? AND r.case_id=? AND r.relation_type='entrusting'
                  AND r.delete_flag=0 AND p.delete_flag=0 ORDER BY r.sort_order,r.create_time,r.id
                """,(rs,n)-> {
                    var party=new CaseIntakeDetailVO.EntrustingParty();party.setId(rs.getString("id"));
                    party.setName(rs.getString("party_name"));return party;
                },row.getTenantId(),row.getId()));
        return result;
    }

    /** 审计收案资料保存及版本变化，不复制案件陈述、联系方式等详细业务资料。 */
    private void recordSave(CaseRecord before,CaseRecord after,RequestContext context) {
        var record=new CaseChangeRecord();record.setId(IdWorker.getIdStr());record.setTenantId(after.getTenantId());
        record.setCaseId(after.getId());record.setOperationType("intake_save");
        record.setOperatorUserId(context.getUserId());record.setOperatorName(operators.operatorName(context));
        record.setOperateTime(LocalDateTime.now());
        record.setBeforeSnapshotJson(writeJson(Map.of("caseStatus",before.getCaseStatus(),"revision",before.getRevision())));
        record.setAfterSnapshotJson(writeJson(Map.of("caseStatus",after.getCaseStatus(),"currentStage",after.getCurrentStage(),
                "revision",after.getRevision())));
        EntityFillUtils.fillAuditFields(record,context,true);changes.insert(record);
    }

    private List<String> readStages(String value) {
        try { return StringUtils.hasText(value)?json.readValue(value,STRING_LIST):List.of(); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("收案阶段数据格式错误",ex); }
    }

    private String writeJson(Object value) {
        try { return json.writeValueAsString(value); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("收案资料序列化失败",ex); }
    }

    private String blankToNull(String value) { return StringUtils.hasText(value)?value.trim():null; }
}
