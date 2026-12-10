package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.framework.exception.PermissionDeniedException;
import com.lawoffice.system.service.IUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import java.util.Set;
import java.util.stream.Collectors;
import static com.lawoffice.casefile.constant.CaseRules.*;

@Service
@RequiredArgsConstructor
public class CaseAccessServiceImpl implements ICaseAccessService {
    private final CaseRecordMapper records;
    private final IUserService users;
    private final JdbcTemplate jdbc;
    private final ICaseReviewAccessService reviewAccess;

    public QueryWrapper<CaseRecord> visible(RequestContext ctx) {
        if (ctx == null || !StringUtils.hasText(ctx.getUserId()) || !StringUtils.hasText(ctx.getUsername()) || !StringUtils.hasText(ctx.getTenantId())
                || !ctx.getTenantId().equals(TenantContextHolder.getCurrentTenantId())) {
            throw new IllegalArgumentException("缺少有效的用户租户上下文");
        }
        Set<String> codes = permissionCodes(ctx);
        QueryWrapper<CaseRecord> query=new QueryWrapper<>();
        query.eq("tenant_id",ctx.getTenantId()).eq("delete_flag",0);
        if (!codes.contains(VIEW) && !codes.contains(EDIT)) return query.apply("1=0");
        if (users.isCurrentTenantAdministrator(ctx.getUserId())) return query;
        // 财务主管需要查看案件资料后填写意见，沿用相同的当前租户边界。
        if (reviewAccess.isFinanceManager(ctx)) return query;
        boolean riskManager=reviewAccess.isRiskManager(ctx);
        return query.and(w -> {
            w.eq("create_by",ctx.getUsername()).or().apply("EXISTS (SELECT 1 FROM case_user_relation r WHERE r.case_id=case_record.id "
                    + "AND r.tenant_id=case_record.tenant_id AND r.delete_flag=0 AND r.user_id={0} "
                    + "AND r.relation_type IN ('lead_lawyer','co_lawyer','legal_assistant','business_manager'))",ctx.getUserId());
            if (riskManager) {
                w.or().in("case_status",REVIEW,CONTRACT_PENDING,CLOSE_RISK_PENDING);
                w.or().apply("EXISTS (SELECT 1 FROM case_stage_instance s WHERE s.case_id=case_record.id "
                        + "AND s.tenant_id=case_record.tenant_id AND s.delete_flag=0 AND s.reviewer_user_id={0})",ctx.getUserId());
                w.or().apply("EXISTS (SELECT 1 FROM case_opinion o WHERE o.case_id=case_record.id "
                        + "AND o.tenant_id=case_record.tenant_id AND o.delete_flag=0 AND o.reviewer_user_id={0})",ctx.getUserId());
                // 申请审核独立于案件阶段，非成员主管仍需查看本租户待审申请及本人审核历史。
                w.or().apply("EXISTS (SELECT 1 FROM case_contract_application a WHERE a.case_id=case_record.id "
                        + "AND a.tenant_id=case_record.tenant_id AND a.delete_flag=0 "
                        + "AND (a.application_status='pending' OR a.reviewer_user_id={0}))",ctx.getUserId());
                w.or().apply("EXISTS (SELECT 1 FROM case_letter a WHERE a.case_id=case_record.id "
                        + "AND a.tenant_id=case_record.tenant_id AND a.delete_flag=0 "
                        + "AND (a.letter_status='pending' OR a.reviewer_user_id={0}))",ctx.getUserId());
            }
        });
    }

    public CaseRecord require(String id, RequestContext ctx, boolean lock, Long revision) {
        var query=visible(ctx).eq("id",id);
        if (lock) query.last("FOR UPDATE");
        CaseRecord row=records.selectOne(query);
        if (row==null) throw new IllegalArgumentException("案件不存在或无权访问");
        if (revision!=null && !revision.equals(row.getRevision())) throw new IllegalArgumentException("案件已更新，请刷新");
        if (lock && CaseRules.isReadOnlyCaseStatus(row.getCaseStatus()))
            throw new IllegalArgumentException("案件结案后已进入只读阶段，不能修改业务资料");
        return row;
    }

    @Override
    public CaseRecord requireArchiveSubmission(String id,RequestContext ctx,Long revision) {
        var row=records.selectOne(visible(ctx).eq("id",id).last("FOR UPDATE"));
        if (row==null) throw new IllegalArgumentException("案件不存在或无权访问");
        if (revision!=null && !revision.equals(row.getRevision())) throw new IllegalArgumentException("案件已更新，请刷新");
        if (!CaseRules.CLOSED_UNARCHIVED.equals(row.getCaseStatus())
                && !CaseRules.CLOSE_FINANCE_PENDING.equals(row.getCaseStatus())
                && !CaseRules.ARCHIVE_PENDING.equals(row.getCaseStatus()))
            throw new IllegalArgumentException("仅结案审核通过或历史待归档的案件可以提交归档");
        return row;
    }

    public void requireHandler(CaseRecord row, RequestContext ctx) {
        Integer count=jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_user_relation WHERE tenant_id=? AND case_id=? AND user_id=?
                  AND delete_flag=0 AND relation_type='lead_lawyer'
                """,Integer.class,ctx.getTenantId(),row.getId(),ctx.getUserId());
        if (count==null || count==0) throw new IllegalArgumentException("仅本案主办律师可操作");
    }

    @Override
    public void requireDraftHandler(CaseRecord row, RequestContext ctx) {
        Integer count=jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_user_relation WHERE tenant_id=? AND case_id=? AND user_id=?
                  AND delete_flag=0 AND relation_type='lead_lawyer'
                """,Integer.class,ctx.getTenantId(),row.getId(),ctx.getUserId());
        if (count==null || count==0 || reviewAccess.isRiskManager(ctx) || reviewAccess.isFinanceManager(ctx)) {
            throw new IllegalArgumentException("仅本案主办律师可操作草稿业务");
        }
    }

    @Override
    public boolean canViewOperationLog(CaseRecord row, RequestContext ctx) {
        if (reviewAccess.isRiskManager(ctx) || reviewAccess.isFinanceManager(ctx)) return true;
        Integer count=jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_user_relation WHERE tenant_id=? AND case_id=? AND user_id=?
                  AND delete_flag=0 AND relation_type='lead_lawyer'
                """,Integer.class,ctx.getTenantId(),row.getId(),ctx.getUserId());
        return count!=null && count>0;
    }

    @Override
    public void requireOperationLogAccess(CaseRecord row, RequestContext ctx) {
        if (!canViewOperationLog(row,ctx)) {
            throw new IllegalArgumentException("仅主办律师、风控主管和财务主管可查看案件操作日志");
        }
    }

    @Override
    public void requireAdministrator(RequestContext ctx) {
        if (ctx == null || !StringUtils.hasText(ctx.getUserId()) || !StringUtils.hasText(ctx.getTenantId())
                || !ctx.getTenantId().equals(TenantContextHolder.getCurrentTenantId())
                || !permissionCodes(ctx).contains(EDIT) || !users.isCurrentTenantAdministrator(ctx.getUserId())) {
            throw new PermissionDeniedException("此操作需要当前租户管理员身份和案件编辑权限", EDIT);
        }
    }

    /** 文档中心也调用案件可见范围，需独立校验当前租户生效的案件权限。 */
    private Set<String> permissionCodes(RequestContext ctx) {
        return users.getUserPermissionsInCurrentTenant(ctx.getUserId()).stream()
                .map(permission -> permission.getPerms())
                .filter(StringUtils::hasText)
                .collect(Collectors.toSet());
    }
}
