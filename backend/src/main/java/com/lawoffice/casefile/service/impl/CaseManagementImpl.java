package com.lawoffice.casefile.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.constant.CaseType;
import com.lawoffice.casefile.entity.*;
import com.lawoffice.casefile.mapper.*;
import com.lawoffice.casefile.req.CaseRequest.*;
import com.lawoffice.casefile.service.*;
import com.lawoffice.casefile.vo.CaseRecordVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.casefile.vo.CasePageVO;
import com.lawoffice.util.EntityFillUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import static com.lawoffice.casefile.constant.CaseRules.*;

@Service
@RequiredArgsConstructor
public class CaseManagementImpl implements ICaseManagement {
    private final CaseRecordMapper records;
    private final CaseCauseMapper causes;
    private final ICaseNumberService numbers;
    private final ICaseAccessService access;
    private final ICaseRelations relations;
    private final CaseChangeRecordMapper changes;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;
    private final ICasePageService pageService;
    private final ICaseReviewAccessService operators;

    @Transactional(readOnly = true)
    public CasePageVO page(Page req, RequestContext ctx) {
        return pageService.page(req,ctx);
    }
    @Transactional(readOnly=true)
    public Map<String,Object> detail(String id,RequestContext ctx) {
        CaseRecord row=access.require(id,ctx,false,null);
        var result=snapshot(row);
        fillDetailNames(row,(CaseRecordVO) result.get("record"));
        return result;
    }

    /** 详情通过案件权限后才解析所属分所和录入人，不在列表或审计快照中逐条查询。 */
    private void fillDetailNames(CaseRecord row,CaseRecordVO view) {
        List<String> tenantNames=jdbc.queryForList(
                "SELECT name FROM sys_tenant WHERE id=? AND delete_flag=0",String.class,row.getTenantId());
        view.setTenantName(tenantNames.isEmpty()?null:tenantNames.get(0));
        view.setCreatorName(row.getCreateBy());
        if (!StringUtils.hasText(row.getCreateBy())) return;
        List<String> creatorNames=jdbc.queryForList("""
                SELECT u.realname FROM sys_user u
                JOIN sys_user_tenant t ON t.user_id=u.id AND t.tenant_id=? AND t.status='1' AND t.delete_flag=0
                WHERE u.username=? AND u.delete_flag=0
                """,String.class,row.getTenantId(),row.getCreateBy());
        if (!creatorNames.isEmpty() && StringUtils.hasText(creatorNames.get(0))) {
            view.setCreatorName(creatorNames.get(0));
        }
    }

    /** 使用同一份脱敏视图保存审计，避免证件原文被复制进 JSON。 */
    private Map<String,Object> snapshot(CaseRecord row) {
        var result=new LinkedHashMap<>(relations.read(row));
        result.put("record",BeanUtil.copyProperties(row,CaseRecordVO.class));
        return result;
    }

    @Transactional(rollbackFor=Exception.class)
    public Map<String,Object> save(Draft req,RequestContext ctx) {
        // 创建草稿也要确认请求属性中的租户与当前线程租户一致，编号和业务数据才能原子落在同一租户。
        access.visible(ctx);
        var type=Arrays.stream(CaseType.values()).filter(t->t.code().equals(req.caseType())).findFirst()
                .orElseThrow(()->new IllegalArgumentException("未知案件类型"));
        boolean fresh=!StringUtils.hasText(req.id());
        CaseRecord row;
        Map<String,Object> before=null;
        if (fresh) {
            if (!StringUtils.hasText(ctx.getUserId())) throw new IllegalArgumentException("缺少用户信息");
            row=new CaseRecord();
            row.setId(IdWorker.getIdStr());
            row.setTenantId(ctx.getTenantId());
            LocalDate caseDate=LocalDate.now(ZoneId.of("Asia/Shanghai"));
            row.setCaseNo(numbers.allocate(type,caseDate));
            row.setCaseSerialNo(numbers.allocateSerial(caseDate));
            row.setCaseStatus(DRAFT);
            row.setCurrentStage(DRAFT);
            row.setCaseType(type.code());
            row.setRevision(0L);
        } else {
            if (req.revision()==null) throw new IllegalArgumentException("修改草稿需要版本号");
            row=editable(new Change(req.id(),req.revision()),ctx);
            if (!row.getCaseType().equals(req.caseType())) throw new IllegalArgumentException("案件类型已锁定");
            before=snapshot(row);
        }
        applyDetails(row,req);
        row.setRevision(row.getRevision()+1);
        EntityFillUtils.fillAuditFields(row,ctx,fresh);
        if (fresh) records.insert(row); else records.updateById(row);
        List<Member> members = fresh ? initialMembers(req.members(), ctx.getUserId()) : preserveLeadMember(row, req.members());
        relations.members(row,members,ctx);
        relations.parties(row,req.parties(),false,ctx);
        var after=snapshot(row);
        audit(row,fresh?"create":"edit",before,after,ctx);
        return after;
    }

    /** 首次保存时以登录人为唯一主办律师，其他角色沿用表单顺序。 */
    private List<Member> initialMembers(List<Member> requested, String creatorId) {
        List<Member> members = new ArrayList<>(requested);
        members.removeIf(member -> LEAD.equals(member.relationType()));
        members.add(0, new Member(creatorId, LEAD));
        if (members.size() > MAX_MEMBERS) {
            throw new IllegalArgumentException("案件参与人最多 " + MAX_MEMBERS + " 条（含主办律师）");
        }
        return members;
    }

    /** 编辑和管理员调整参与人时固定原主办律师，拒绝客户端替换或移除主办关系。 */
    private List<Member> preserveLeadMember(CaseRecord row, List<Member> requested) {
        List<String> leadIds = jdbc.queryForList("""
                SELECT user_id FROM case_user_relation
                WHERE tenant_id=? AND case_id=? AND relation_type=? AND delete_flag=0
                """, String.class, row.getTenantId(), row.getId(), LEAD);
        if (leadIds.size() != 1) throw new IllegalArgumentException("案件必须且只能保留一名主办律师");
        String leadId = leadIds.get(0);
        if (requested.stream().anyMatch(member -> LEAD.equals(member.relationType())
                && !leadId.equals(member.userId()))) {
            throw new IllegalArgumentException("主办律师不能修改");
        }
        List<Member> members = new ArrayList<>(requested);
        members.removeIf(member -> LEAD.equals(member.relationType()));
        members.add(0, new Member(leadId, LEAD));
        if (members.size() > MAX_MEMBERS) {
            throw new IllegalArgumentException("案件参与人最多 " + MAX_MEMBERS + " 条（含主办律师）");
        }
        return members;
    }

    /** 从当前租户的部门和字典节点生成快照，清除不再适用的字段。 */
    private void applyDetails(CaseRecord row,Draft req) {
        if (req.bidStatus()!=null && !BID_STATUSES.contains(req.bidStatus())) throw new IllegalArgumentException("竞标状态无效");
        row.setBidStatus(req.bidStatus());
        row.setInternalProject(req.internalProject());
        if (!Set.of(PUBLIC_SOURCE,PERSONAL_SOURCE).contains(req.sourceType())) throw new IllegalArgumentException("案源不合法");
        boolean pub=PUBLIC_SOURCE.equals(req.sourceType());
        if (!pub && (StringUtils.hasText(req.sourceDepartId()) || StringUtils.hasText(req.marketDepartId())))
            throw new IllegalArgumentException("个人案源不能填写公共案源部门");
        row.setRemark(req.remark());
        row.setSourceType(req.sourceType());
        row.setSourceDepartName(pub?department(req.sourceDepartId(),row):null);
        row.setMarketDepartName(pub?department(req.marketDepartId(),row):null);
        row.setSourceDepartId(pub?req.sourceDepartId():null);
        row.setMarketDepartId(pub?req.marketDepartId():null);
        boolean project=CaseType.NON_LITIGATION.code().equals(row.getCaseType());
        boolean criminal=CaseType.CRIMINAL.code().equals(row.getCaseType());
        if (criminal && (req.criminalType()==null || !CRIMINAL_TYPES.contains(req.criminalType())))
            throw new IllegalArgumentException("请选择有效的刑事类型");
        row.setCriminalType(criminal?req.criminalType():null);
        boolean projectNameRequired = project || CaseType.BID_ENTRY.code().equals(row.getCaseType());
        if (projectNameRequired && !StringUtils.hasText(req.projectName()))
            throw new IllegalArgumentException("项目名称必填");
        if (project && !StringUtils.hasText(req.projectTypeId()))
            throw new IllegalArgumentException("请选择项目类型");
        var projectType=project?node(req.projectTypeId(),PROJECT,row):null;
        row.setProjectTypeId(project?projectType.getId():null);
        row.setProjectTypeNameSnapshot(project?projectType.getCauseName():null);
        row.setProjectName(projectNameRequired?req.projectName().trim():null);
        CaseCause cause = null;
        if (CAUSES.contains(row.getCaseType())) {
            if (!StringUtils.hasText(req.causeId())) throw new IllegalArgumentException("请选择案由");
            cause = node(req.causeId(),row.getCaseType(),row);
        }
        row.setCauseId(cause==null?null:cause.getId());
        row.setCauseNameSnapshot(cause==null?null:cause.getCauseName());
        row.setCauseCategorySnapshot(cause==null?null:cause.getCauseCategory());
        row.setCaseTitle(generatedTitle(row.getCaseType(), req, cause));
    }

    /** 案件名称由案件类型、当事人快照和目录节点生成，不采信客户端提交的名称。 */
    private String generatedTitle(String caseType, Draft req, CaseCause cause) {
        List<Party> parties = req.parties() == null ? List.of() : req.parties();
        String entrustingNames = partyNames(parties, "entrusting");
        String opponentNames = partyNames(parties, "relative_opponent");
        if (!StringUtils.hasText(entrustingNames)) throw new IllegalArgumentException("请至少添加一名委托人");
        if (!StringUtils.hasText(opponentNames)) throw new IllegalArgumentException("请至少添加一名利益相对方");

        String title;
        if (CaseType.NON_LITIGATION.code().equals(caseType) || CaseType.BID_ENTRY.code().equals(caseType)) {
            title = req.projectName().trim();
        } else if (CaseType.LEGAL_ADVISER.code().equals(caseType)) {
            title = entrustingNames + "法律顾问";
        } else if (CaseType.CRIMINAL.code().equals(caseType)) {
            String suspectNames = partyNames(parties, "criminal_suspect");
            if (!StringUtils.hasText(suspectNames)) throw new IllegalArgumentException("请至少添加一名犯罪嫌疑人");
            if (cause == null) throw new IllegalArgumentException("请选择案由");
            title = suspectNames + "涉嫌“" + cause.getCauseName() + "”";
        } else {
            if (cause == null) throw new IllegalArgumentException("请选择案由");
            title = entrustingNames + "与" + opponentNames + cause.getCauseName()
                    + (CaseType.CIVIL.code().equals(caseType) ? "案" : "");
        }
        if (title.length() > 200) throw new IllegalArgumentException("自动生成的案件名称超过200个字符");
        return title;
    }

    /** 同一角色的多个主体按录入顺序拼接，避免重复名称扩展案件标题。 */
    private String partyNames(List<Party> parties, String relationType) {
        return parties.stream()
                .filter(Objects::nonNull)
                .filter(party -> relationType.equals(party.relationType()))
                .map(Party::partyName)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .collect(java.util.stream.Collectors.joining("、"));
    }

    /** 拒绝跨租户和已删除部门。 */
    private String department(String id,CaseRecord row) {
        var names=jdbc.queryForList("SELECT depart_name FROM sys_depart WHERE id=? AND tenant_id=? AND delete_flag=0",
                String.class,id,row.getTenantId());
        if (names.isEmpty()) throw new IllegalArgumentException("公共案源部门无效");
        return names.get(0);
    }

    /** 节点必须属于案件对应分类且可选。 */
    private CaseCause node(String id,String category,CaseRecord row) {
        var node=causes.selectOne(new QueryWrapper<CaseCause>().eq("tenant_id",row.getTenantId()).eq("id",id)
                .eq("cause_category",category).eq("status",ENABLED).eq("delete_flag",0).last("FOR UPDATE"));
        if (node==null) throw new IllegalArgumentException("案由或项目类型无效");
        return node;
    }

    /** 锁定当前版本，防止审核中、办理中和归档案件被草稿入口覆盖。 */
    private CaseRecord editable(Change req, RequestContext ctx) {
        CaseRecord row=access.require(req.id(),ctx,true,req.revision());
        if (!Set.of(DRAFT,INTAKE_REJECTED).contains(row.getCaseStatus())) {
            throw new IllegalArgumentException("仅草稿或风控退回案件可编辑");
        }
        access.requireDraftHandler(row,ctx);
        return row;
    }

    @Transactional(rollbackFor=Exception.class)
    public void delete(Change req,RequestContext ctx) {
        var row=editable(req,ctx);
        audit(row,"delete",snapshot(row),null,ctx);
        EntityFillUtils.fillDeleteFields(row,ctx.getUsername());
        records.updateById(row);
    }

    @Transactional(rollbackFor=Exception.class)
    public void changeMembers(Members req,RequestContext ctx) {
        var row=access.require(req.id(),ctx,true,req.revision());
        access.requireHandler(row,ctx);
        if (!PROCESSING.equals(row.getCaseStatus())) throw new IllegalArgumentException("仅办理中可受控变更参与人");
        var before=snapshot(row);
        relations.members(row,preserveLeadMember(row,req.members()),ctx);
        relations.requireSubmittable(row);
        finishChange(row,"change_members",before,ctx);
    }

    @Transactional(rollbackFor=Exception.class)
    public void append(Change req,List<Party> rows,RequestContext ctx) {
        var row=editable(req,ctx);
        var before=snapshot(row);
        relations.parties(row,rows,true,ctx);
        finishChange(row,"import_parties",before,ctx);
    }

    /** 关系变更同样推进主记录版本。 */
    private void finishChange(CaseRecord row,String operation,Object before,RequestContext ctx) {
        row.setRevision(row.getRevision()+1);
        EntityFillUtils.fillAuditFields(row,ctx,false);
        records.updateById(row);
        audit(row,operation,before,snapshot(row),ctx);
    }

    /** 与业务写入共用事务，快照只接收详情层已脱敏数据。 */
    private void audit(CaseRecord row,String operation,Object before,Object after,RequestContext ctx) {
        var entry=new CaseChangeRecord();
        entry.setId(IdWorker.getIdStr());
        entry.setTenantId(row.getTenantId());
        entry.setCaseId(row.getId());
        entry.setOperationType(operation);
        entry.setOperatorUserId(ctx.getUserId());
        entry.setOperatorName(operators.operatorName(ctx));
        entry.setOperateTime(java.time.LocalDateTime.now());
        try {
            if (before!=null) entry.setBeforeSnapshotJson(json.writeValueAsString(before));
            if (after!=null) entry.setAfterSnapshotJson(json.writeValueAsString(after));
        } catch (JsonProcessingException ex) { throw new IllegalStateException("案件变更记录序列化失败",ex); }
        EntityFillUtils.fillAuditFields(entry,ctx,true);
        changes.insert(entry);
    }

    public List<Map<String,Object>> history(String id,RequestContext ctx) {
        CaseRecord row=access.require(id,ctx,false,null);
        access.requireOperationLogAccess(row,ctx);
        return jdbc.queryForList("""
                SELECT c.operation_type AS operationType,
                       CASE WHEN NULLIF(TRIM(c.operator_name),'') IS NULL
                                  OR c.operator_name IN (c.create_by,u.username)
                            THEN COALESCE(NULLIF(TRIM(u.realname),''),c.operator_name)
                            ELSE c.operator_name END AS operatorName,
                       c.operate_time AS operateTime, c.before_snapshot_json AS beforeSnapshot,
                       c.after_snapshot_json AS afterSnapshot
                FROM case_change_record c
                LEFT JOIN sys_user_tenant ut ON ut.user_id=c.operator_user_id AND ut.tenant_id=c.tenant_id
                    AND ut.delete_flag=0 AND ut.status='1'
                LEFT JOIN sys_user u ON u.id=ut.user_id AND u.delete_flag=0
                WHERE c.tenant_id=? AND c.case_id=? AND c.delete_flag=0 ORDER BY c.operate_time DESC,c.id DESC
                """,ctx.getTenantId(),id);
    }
}
