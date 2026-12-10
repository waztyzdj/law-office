package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.document.dto.BusinessDocumentAccessContext;
import com.lawoffice.document.service.IBusinessDocumentProvider;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.SysFileRelation;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 将案件附件纳入文档中心，并沿用案件列表的租户和参与人数据权限。 */
@Component
@RequiredArgsConstructor
public class CaseBusinessDocumentProvider implements IBusinessDocumentProvider {

    private final CaseRecordMapper records;
    private final ICaseAccessService access;
    private final ICaseReviewAccessService reviewAccess;
    private final JdbcTemplate jdbc;

    @Override
    public String bizType() {
        return CaseRules.BIZ_TYPE;
    }

    @Override
    public String moduleName() {
        return "案件管理";
    }

    @Override
    public Map<String, String> resolveRecordNames(
            Collection<String> bizIds,
            BusinessDocumentAccessContext context) {
        return findAccessibleRecords(bizIds, context).stream()
                .collect(Collectors.toMap(
                        CaseRecord::getId,
                        record -> record.getCaseNo() + " " + record.getCaseTitle(),
                        (left, right) -> left,
                        LinkedHashMap::new));
    }

    @Override
    public boolean canAccess(String bizId, BusinessDocumentAccessContext context) {
        if (!StringUtils.hasText(bizId)) {
            return false;
        }
        return !findAccessibleRecords(List.of(bizId), context).isEmpty();
    }

    @Override
    public boolean canAccess(SysFileRelation relation, BusinessDocumentAccessContext context) {
        if (relation == null || !canAccess(relation.getBizId(), context)) return false;
        if (!CaseRules.INVOICE_FILE_PURPOSE.equals(relation.getBizPurpose())) return true;
        RequestContext requestContext = toRequestContext(context);
        if (requestContext == null) return false;
        Integer activeApprovedInvoice = jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_invoice
                WHERE tenant_id=? AND case_id=? AND file_relation_id=?
                  AND invoice_status IN ('approved','issued') AND delete_flag=0
                """, Integer.class, context.tenantId(), relation.getBizId(), relation.getId());
        if (activeApprovedInvoice == null || activeApprovedInvoice == 0) return false;
        if (reviewAccess.isFinanceManager(requestContext)) return true;
        Integer lead = jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_user_relation
                WHERE tenant_id=? AND case_id=? AND user_id=? AND relation_type='lead_lawyer' AND delete_flag=0
                """, Integer.class, context.tenantId(), relation.getBizId(), context.userId());
        return lead != null && lead > 0;
    }

    @Override
    public Set<String> filterAccessibleBizIds(
            Collection<String> bizIds,
            BusinessDocumentAccessContext context) {
        return findAccessibleRecords(bizIds, context).stream()
                .map(CaseRecord::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** 一次批量查询过滤已删除案件、其他租户和当前用户无权访问的记录。 */
    private List<CaseRecord> findAccessibleRecords(
            Collection<String> bizIds,
            BusinessDocumentAccessContext context) {
        if (context == null || !StringUtils.hasText(context.userId())
                || !StringUtils.hasText(context.tenantId()) || bizIds == null || bizIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> ids = bizIds.stream()
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Collections.emptyList();
        }

        RequestContext requestContext = toRequestContext(context);
        if (requestContext == null) return Collections.emptyList();
        QueryWrapper<CaseRecord> query = access.visible(requestContext)
                .in("id", ids)
                .select("id", "case_no", "case_title");
        return records.selectList(query);
    }

    private RequestContext toRequestContext(BusinessDocumentAccessContext context) {
        if (context == null || !StringUtils.hasText(context.userId()) || !StringUtils.hasText(context.tenantId())) {
            return null;
        }
        return RequestContext.builder()
                .username(context.username())
                .userId(context.userId())
                .tenantId(context.tenantId())
                .build();
    }
}
