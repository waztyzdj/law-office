package com.lawoffice.casefile.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.req.CaseRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICasePageService;
import com.lawoffice.casefile.vo.CaseLifecycleDetailVO;
import com.lawoffice.casefile.vo.CasePageVO;
import com.lawoffice.casefile.vo.CaseRecordVO;
import com.lawoffice.framework.dto.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.*;

import static com.lawoffice.casefile.constant.CaseRules.*;

/** 仅在案件可见范围上追加筛选；列表摘要按页批量读取，不加载主体证件或逐案调用详情服务。 */
@Service @RequiredArgsConstructor
public class CasePageServiceImpl implements ICasePageService {
    private static final String INFO=" FROM case_intake_info i WHERE i.tenant_id=case_record.tenant_id AND i.case_id=case_record.id AND i.delete_flag=0";
    private static final String PARTY=" FROM case_party_relation p JOIN case_party a ON a.id=p.party_id AND a.tenant_id=p.tenant_id AND a.case_id=p.case_id AND a.delete_flag=0 WHERE p.tenant_id=case_record.tenant_id AND p.case_id=case_record.id AND p.delete_flag=0";
    /** 与详情阶段归一规则一致，兼容 current_stage 尚未填入标准阶段编码的旧案件。 */
    private static final String NORMALIZED_CASE_STAGE="(CASE "
            + "WHEN case_record.case_status IN ('close_finance_pending','closed_unarchived','archive_pending','archived') THEN 'archive' "
            + "WHEN case_record.current_stage IN ('intake','contract','closing','archive') THEN case_record.current_stage "
            + "WHEN case_record.case_status IN ('draft','risk_review','intake_approved','intake_rejected') THEN 'intake' "
            + "WHEN case_record.case_status IN ('contract_pending','contract_approved','contract_rejected','contract_changing','contract_terminating','contract_effective','contract_terminated','processing') THEN 'contract' "
            + "WHEN case_record.case_status IN ('close_risk_pending','close_finance_pending','close_rejected','closing') THEN 'closing' "
            + "ELSE 'archive' END)";
    private static final String RECEIVABLE="COALESCE((SELECT s.cumulative_receivable FROM case_finance_summary s WHERE s.tenant_id=case_record.tenant_id AND s.case_id=case_record.id AND s.delete_flag=0 LIMIT 1),(SELECT COALESCE(f.cumulative_receivable,f.target_amount,0) FROM case_intake_fee f WHERE f.tenant_id=case_record.tenant_id AND f.case_id=case_record.id AND f.delete_flag=0 LIMIT 1),0)";
    private static final String RECEIVED="COALESCE((SELECT s.cumulative_received FROM case_finance_summary s WHERE s.tenant_id=case_record.tenant_id AND s.case_id=case_record.id AND s.delete_flag=0 LIMIT 1),0)";
    private final CaseRecordMapper records;
    private final ICaseAccessService access;
    private final JdbcTemplate jdbc;

    @Override @Transactional(readOnly=true)
    public CasePageVO page(CaseRequest.Page request,RequestContext context) {
        var query=buildQuery(request,context);
        Map<String,Long> counts=new LinkedHashMap<>();
        records.selectMaps(query.clone().select("case_type","COUNT(*) AS qty").groupBy("case_type"))
                .forEach(row -> counts.put((String)row.get("case_type"),((Number)row.get("qty")).longValue()));
        query.eq(StringUtils.hasText(request.getCaseType()),"case_type",request.getCaseType());
        boolean ascending=Boolean.TRUE.equals(request.getAscending());
        String sort=switch (request.getSortBy()==null ? "created" : request.getSortBy()) {
            case "updated" -> "COALESCE(update_time,create_time)";
            case "receivable" -> RECEIVABLE;
            case "received" -> RECEIVED;
            default -> "create_time";
        };
        query.orderBy(true,ascending,sort).orderBy(true,ascending,"id");
        var page=records.selectPage(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(request.getPageNum(),request.getPageSize()),query);
        var rows=page.getRecords().stream().map(row -> BeanUtil.copyProperties(row,CaseRecordVO.class)).toList();
        fillSummaries(rows,context.getTenantId());
        return new CasePageVO(rows,page.getTotal(),request.getPageNum(),request.getPageSize(),counts);
    }

    @Override @Transactional(readOnly=true)
    public long countMine(RequestContext context) {
        var request=new CaseRequest.Page();
        request.setScope("mine");
        return records.selectCount(buildQuery(request,context));
    }

    /** 每种条件只收紧已授权范围；多选同字段用 IN，多个字段之间用 AND。 */
    private QueryWrapper<CaseRecord> buildQuery(CaseRequest.Page request,RequestContext context) {
        var query=access.visible(context);
        query.eq(StringUtils.hasText(request.getCaseStatus()),"case_status",request.getCaseStatus());
        if (StringUtils.hasText(request.getCurrentStage())) query.apply(NORMALIZED_CASE_STAGE+"={0}",request.getCurrentStage());
        query.eq(StringUtils.hasText(request.getSourceType()),"source_type",request.getSourceType());
        query.eq(StringUtils.hasText(request.getBidStatus()),"bid_status",request.getBidStatus());
        query.eq(request.getInternalProject()!=null,"internal_project",request.getInternalProject());
        in(query,"source_type",request.getSourceTypes());in(query,"case_status",request.getCaseStatuses());
        String scope=request.getScope();
        if ("public".equals(scope)) query.eq("source_type",PUBLIC_SOURCE);
        else if ("history".equals(scope)) query.in("case_status",ARCHIVED,CANCELED);
        else if ("mine".equals(scope)) {
            query.apply("EXISTS (SELECT 1 FROM case_user_relation r WHERE r.tenant_id=case_record.tenant_id "
                    + "AND r.case_id=case_record.id AND r.delete_flag=0 AND r.user_id={0} "
                    + "AND r.relation_type IN ('lead_lawyer','co_lawyer','legal_assistant','business_manager'))",
                    context.getUserId());
        } else if (scope!=null && !"all".equals(scope)) member(query,scope,List.of(context.getUserId()));
        contains(query,"case_no",request.getCaseNo());contains(query,"case_serial_no",request.getCaseSerialNo());
        contains(query,"case_title",request.getCaseTitle());
        if (StringUtils.hasText(request.getKeyword())) {
            String value=literalPattern(request.getKeyword());
            query.and(w -> w.apply("case_no LIKE {0} ESCAPE '!'",value).or()
                    .apply("case_serial_no LIKE {0} ESCAPE '!'",value).or().apply("case_title LIKE {0} ESCAPE '!'",value).or()
                    .apply("EXISTS (SELECT 1"+PARTY+" AND p.relation_type='entrusting' AND p.relation_name_snapshot LIKE {0} ESCAPE '!')",value));
        }
        party(query,"entrusting",request.getEntrustingName());party(query,"relative_opponent",request.getOpponentName());
        party(query,"interested_party",request.getInterestedPartyName());party(query,"criminal_suspect",request.getCriminalSuspectName());
        member(query,LEAD,request.getLeadLawyerIds());member(query,CO,request.getCoLawyerIds());member(query,ASSIST,request.getLegalAssistantIds());
        infoContains(query,"case_description",request.getCaseDescription());infoContains(query,"overseas_countries",request.getOverseasCountries());
        if (request.getLegalAid()!=null) query.apply("EXISTS (SELECT 1"+INFO+" AND i.legal_aid={0})",request.getLegalAid());
        if (StringUtils.hasText(request.getFeeMethod())) query.apply("EXISTS (SELECT 1 FROM case_intake_fee f WHERE f.tenant_id=case_record.tenant_id AND f.case_id=case_record.id AND f.delete_flag=0 AND f.fee_method={0})",request.getFeeMethod());
        range(query,"(SELECT i.create_time"+INFO+" LIMIT 1)",request.getReceivedFrom(),request.getReceivedTo());
        range(query,stageTime("intake","reviewed_at",false),request.getReviewedFrom(),request.getReviewedTo());
        range(query,stageTime("closing","submitted_at",false),request.getClosureAppliedFrom(),request.getClosureAppliedTo());
        range(query,stageTime("closing","reviewed_at",true),request.getClosureApprovedFrom(),request.getClosureApprovedTo());
        range(query,"(SELECT MAX(c.effective_at) FROM case_contract c JOIN sys_file_relation r ON r.id=c.file_relation_id AND r.tenant_id=c.tenant_id AND r.biz_type='case' AND r.biz_id=c.case_id AND r.relation_type=1 AND r.delete_flag=0 JOIN sys_files f ON f.id=r.file_id AND f.tenant_id=r.tenant_id AND f.delete_flag=0 WHERE c.tenant_id=case_record.tenant_id AND c.case_id=case_record.id AND c.delete_flag=0 AND c.contract_type='formal' AND c.contract_status IN ('effective','terminated'))",
                request.getContractEffectiveFrom(),request.getContractEffectiveTo());
        return query;
    }

    /** ESCAPE 使用固定字符 !，避免 SQL 模式影响反斜杠，同时将 % 和 _ 作为普通输入匹配。 */
    private String literalPattern(String value) { return "%"+value.trim().replace("!","!!").replace("%","!%").replace("_","!_")+"%"; }
    private void contains(QueryWrapper<CaseRecord> query,String column,String value) {
        if (StringUtils.hasText(value)) query.apply(column+" LIKE {0} ESCAPE '!'",literalPattern(value));
    }
    private void in(QueryWrapper<CaseRecord> query,String column,List<String> values) {
        if (values!=null && !values.isEmpty()) query.in(column,values);
    }
    private void infoContains(QueryWrapper<CaseRecord> query,String column,String value) {
        if (StringUtils.hasText(value)) query.apply("EXISTS (SELECT 1"+INFO+" AND i."+column+" LIKE {0} ESCAPE '!')",literalPattern(value));
    }
    private void party(QueryWrapper<CaseRecord> query,String role,String name) {
        if (StringUtils.hasText(name)) query.apply("EXISTS (SELECT 1"+PARTY+" AND p.relation_type={0} AND p.relation_name_snapshot LIKE {1} ESCAPE '!')",role,literalPattern(name));
    }
    private void member(QueryWrapper<CaseRecord> query,String role,List<String> ids) {
        if (ids==null || ids.isEmpty()) return;
        // 角色与用户必须在同一条本案关系上匹配，同名用户不构成命中。
        query.and(w -> { for (String id:ids) w.or().apply("EXISTS (SELECT 1 FROM case_user_relation r WHERE r.tenant_id=case_record.tenant_id AND r.case_id=case_record.id AND r.delete_flag=0 AND r.relation_type={0} AND r.user_id={1})",role,id); });
    }
    /** 依阶段尝试号取最新事实，审核日期不能被旧轮已审核时间误命中。 */
    private String stageTime(String stage,String column,boolean approvedOnly) {
        String value=approvedOnly ? "CASE WHEN s.stage_status='approved' THEN s."+column+" ELSE NULL END" : "s."+column;
        return "(SELECT "+value+" FROM case_stage_instance s WHERE s.tenant_id=case_record.tenant_id AND s.case_id=case_record.id AND s.delete_flag=0 AND s.stage_code='"+stage+"' ORDER BY s.attempt_no DESC,s.id DESC LIMIT 1)";
    }
    /** 本地日期按数据库上海业务时间使用 [当天零点,结束日次日零点)，覆盖整天且保留索引比较。 */
    private void range(QueryWrapper<CaseRecord> query,String expression,LocalDate from,LocalDate to) {
        if (from!=null && to!=null && from.isAfter(to)) throw new IllegalArgumentException("日期起始不能晚于结束日期");
        if (from!=null) query.apply(expression+">={0}",from.atStartOfDay());
        if (to!=null) query.apply(expression+"<{0}",to.plusDays(1).atStartOfDay());
    }

    /** 查询次数只随摘要种类固定，金额与排序使用相同事实来源，不暴露客户证件及联系方式。 */
    private void fillSummaries(List<CaseRecordVO> rows,String tenant) {
        if (rows.isEmpty()) return;
        Map<String,CaseRecordVO> byId=new HashMap<>();rows.forEach(row -> byId.put(row.getId(),row));
        var params=Map.of("ids",byId.keySet(),"tenant",tenant);var named=new NamedParameterJdbcTemplate(jdbc);
        var names=new HashMap<String,StringJoiner>();
        named.query("SELECT case_id,user_name_snapshot FROM case_user_relation WHERE tenant_id=:tenant AND case_id IN (:ids) AND delete_flag=0 AND relation_type='lead_lawyer' ORDER BY case_id,create_time,id",params,
                (RowCallbackHandler)rs -> names.computeIfAbsent(rs.getString(1),id -> new StringJoiner("、")).add(Objects.toString(rs.getString(2),"")));
        names.forEach((id,value) -> byId.get(id).setLeadLawyerName(value.toString()));
        var parties=new HashMap<String,Map<String,StringJoiner>>();
        named.query("SELECT p.case_id,p.relation_type,p.relation_name_snapshot FROM case_party_relation p JOIN case_party a ON a.id=p.party_id AND a.tenant_id=p.tenant_id AND a.case_id=p.case_id AND a.delete_flag=0 WHERE p.tenant_id=:tenant AND p.case_id IN (:ids) AND p.delete_flag=0 ORDER BY p.case_id,p.sort_order,p.id",params,
                (RowCallbackHandler)rs -> parties.computeIfAbsent(rs.getString(1),id -> new HashMap<>()).computeIfAbsent(rs.getString(2),role -> new StringJoiner("、")).add(Objects.toString(rs.getString(3),"")));
        parties.forEach((id,roles) -> { var row=byId.get(id);row.setEntrustingNames(joined(roles,"entrusting"));row.setOpponentNames(joined(roles,"relative_opponent"));row.setInterestedPartyNames(joined(roles,"interested_party"));row.setCriminalSuspectNames(joined(roles,"criminal_suspect")); });
        named.query("SELECT case_id,case_description,create_time FROM case_intake_info WHERE tenant_id=:tenant AND case_id IN (:ids) AND delete_flag=0",params,
                (RowCallbackHandler)rs -> { var row=byId.get(rs.getString(1));row.setCaseDescription(rs.getString(2));var time=rs.getTimestamp(3);row.setReceivedAt(time==null ? null : time.toLocalDateTime()); });
        named.query("SELECT case_record.id,"+RECEIVABLE+","+RECEIVED+" FROM case_record WHERE tenant_id=:tenant AND id IN (:ids) AND delete_flag=0",params,
                (RowCallbackHandler)rs -> {byId.get(rs.getString(1)).setCumulativeReceivable(rs.getBigDecimal(2));byId.get(rs.getString(1)).setCumulativeReceived(rs.getBigDecimal(3));});
        List<String> tenantNames=jdbc.queryForList("SELECT name FROM sys_tenant WHERE id=? AND delete_flag=0",String.class,tenant);
        rows.forEach(row -> { row.setTenantName(tenantNames.isEmpty()?null:tenantNames.get(0));if(row.getCumulativeReceivable()==null)row.setCumulativeReceivable(java.math.BigDecimal.ZERO);if(row.getCumulativeReceived()==null)row.setCumulativeReceived(java.math.BigDecimal.ZERO); });
        fillStages(rows,named,params);
    }
    private String joined(Map<String,StringJoiner> names,String role) { return names.containsKey(role) ? names.get(role).toString() : null; }

    /** 最新尝试优先，未落阶段实例的历史案件按原生命周期规则只读兼容。 */
    private void fillStages(List<CaseRecordVO> rows,NamedParameterJdbcTemplate named,Map<String,?> params) {
        var stages=new HashMap<String,Map<String,CaseLifecycleDetailVO.Stage>>();
        named.query("SELECT case_id,stage_code,stage_status,attempt_no,submitted_at,reviewed_at FROM case_stage_instance WHERE tenant_id=:tenant AND case_id IN (:ids) AND delete_flag=0 ORDER BY attempt_no DESC,id DESC",params,
                (RowCallbackHandler)rs -> {var stage=new CaseLifecycleDetailVO.Stage();stage.setStageCode(rs.getString(2));stage.setStageStatus(rs.getString(3));stage.setAttemptNo(rs.getInt(4));var submitted=rs.getTimestamp(5);var reviewed=rs.getTimestamp(6);stage.setSubmittedAt(submitted==null?null:submitted.toLocalDateTime());stage.setReviewedAt(reviewed==null?null:reviewed.toLocalDateTime());stages.computeIfAbsent(rs.getString(1),id -> new HashMap<>()).putIfAbsent(stage.getStageCode(),stage);});
        for (var row:rows) {
            var result=new ArrayList<CaseLifecycleDetailVO.Stage>();
            for (String code:List.of(STAGE_INTAKE,STAGE_CONTRACT,STAGE_CLOSING,STAGE_ARCHIVE)) {
                var stage=stages.getOrDefault(row.getId(),Map.of()).get(code);
                if (stage==null) {stage=new CaseLifecycleDetailVO.Stage();stage.setStageCode(code);stage.setAttemptNo(0);stage.setStageStatus(com.lawoffice.casefile.constant.CaseStageStatuses.derive(row.getCaseStatus(),code,row.getCurrentStage()));}
                result.add(stage);
            }
            row.setStages(result);
        }
    }
}
