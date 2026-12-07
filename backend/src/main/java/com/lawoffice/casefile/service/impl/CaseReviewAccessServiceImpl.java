package com.lawoffice.casefile.service.impl;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.dto.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CaseReviewAccessServiceImpl implements ICaseReviewAccessService {
    private final JdbcTemplate jdbc;

    @Override
    public boolean isRiskManager(RequestContext context) {
        return hasRole(context, false);
    }

    @Override
    public boolean isFinanceManager(RequestContext context) {
        return hasRole(context, true);
    }

    @Override
    public List<String> riskReviewerIds(RequestContext context) {
        return reviewerIds(context,false);
    }

    @Override
    public List<String> financeReviewerIds(RequestContext context) {
        return reviewerIds(context,true);
    }

    /** 收件人与确认权限使用相同的有效角色、账号和租户成员边界。 */
    private List<String> reviewerIds(RequestContext context,boolean finance) {
        requireContext(context);
        String predicate=finance ? "r.role_name=?" : "r.role_code=?";
        return jdbc.queryForList("""
                SELECT DISTINCT u.id FROM sys_role r
                JOIN sys_user_role ur ON ur.role_id=r.id AND ur.tenant_id=r.tenant_id AND ur.delete_flag=0
                JOIN sys_user u ON u.id=ur.user_id AND u.delete_flag=0 AND u.status=1
                JOIN sys_user_tenant ut ON ut.user_id=u.id AND ut.tenant_id=r.tenant_id AND ut.delete_flag=0 AND ut.status='1'
                WHERE r.tenant_id=? AND r.delete_flag=0 AND
                """+predicate+" ORDER BY u.id", String.class, context.getTenantId(),
                finance ? CaseRules.ROLE_FINANCE_NAME : CaseRules.ROLE_RISK);
    }

    @Override
    public String operatorName(RequestContext context) {
        requireContext(context);
        List<String> names=jdbc.queryForList("SELECT realname FROM sys_user WHERE id=? AND delete_flag=0",
                String.class, context.getUserId());
        return !names.isEmpty() && StringUtils.hasText(names.get(0)) ? names.get(0) : context.getUsername();
    }

    /** 角色授权、租户成员关系和账号状态必须同时有效，禁止跨租户复用同名角色。 */
    private boolean hasRole(RequestContext context, boolean finance) {
        requireContext(context);
        String predicate=finance ? "r.role_name=?" : "r.role_code=?";
        Integer count=jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_role r
                JOIN sys_user_role ur ON ur.role_id=r.id AND ur.tenant_id=r.tenant_id AND ur.delete_flag=0
                JOIN sys_user u ON u.id=ur.user_id AND u.delete_flag=0 AND u.status=1
                JOIN sys_user_tenant ut ON ut.user_id=u.id AND ut.tenant_id=r.tenant_id AND ut.delete_flag=0 AND ut.status='1'
                WHERE r.tenant_id=? AND ur.user_id=? AND r.delete_flag=0 AND
                """+predicate, Integer.class, context.getTenantId(),context.getUserId(),
                finance ? CaseRules.ROLE_FINANCE_NAME : CaseRules.ROLE_RISK);
        return count!=null && count>0;
    }

    /** 所有角色查询均绑定当前请求租户，不能由业务参数指定授权范围。 */
    private void requireContext(RequestContext context) {
        if (context==null || !StringUtils.hasText(context.getTenantId()) || !StringUtils.hasText(context.getUserId())
                || !context.getTenantId().equals(TenantContextHolder.getCurrentTenantId())) {
            throw new IllegalArgumentException("缺少有效的用户租户上下文");
        }
    }
}
