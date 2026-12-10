package com.lawoffice.casefile.service.impl;

import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.document.service.IBusinessFileContentPolicy;
import com.lawoffice.framework.dto.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** 发票文件内容读取只开放给案件主办律师及当前租户财务主管。 */
@Component
@RequiredArgsConstructor
public class CaseInvoiceContentPolicy implements IBusinessFileContentPolicy {
    private final JdbcTemplate jdbc;
    private final ICaseAccessService access;
    private final ICaseReviewAccessService reviewers;

    @Override
    public void requireContentAccess(String fileId, RequestContext context) {
        if (context == null || !StringUtils.hasText(context.getTenantId())) {
            throw new IllegalArgumentException("无权访问案件发票文件");
        }
        InvoiceFile invoice = jdbc.query("""
                SELECT r.biz_id AS case_id,i.invoice_status,
                       (r.delete_flag=0 AND i.id IS NOT NULL AND i.delete_flag=0) AS active
                FROM sys_file_relation r
                LEFT JOIN case_invoice i ON i.file_relation_id=r.id AND i.tenant_id=r.tenant_id AND i.case_id=r.biz_id
                WHERE r.tenant_id=? AND r.file_id=? AND r.biz_type='case' AND r.biz_purpose='invoice'
                ORDER BY active DESC LIMIT 1
                """, resultSet -> resultSet.next()
                ? new InvoiceFile(resultSet.getString("case_id"), resultSet.getString("invoice_status"),
                        resultSet.getBoolean("active")) : null,
                context.getTenantId(), fileId);
        if (invoice == null) return;
        if (!invoice.active()) throw new IllegalArgumentException("发票文件关联已失效");
        if (!CaseApplicationRules.APPROVED.equals(invoice.status())
                && !CaseApplicationRules.INVOICE_ISSUED.equals(invoice.status())) {
            throw new IllegalArgumentException("发票审核通过后才可下载");
        }
        CaseRecord row = access.require(invoice.caseId(), context, false, null);
        if (CaseRules.CANCELED.equals(row.getCaseStatus())) {
            throw new IllegalArgumentException("案件已作废，不能获取发票");
        }
        if (reviewers.isFinanceManager(context)) return;
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_user_relation
                WHERE tenant_id=? AND case_id=? AND user_id=? AND relation_type='lead_lawyer' AND delete_flag=0
                """, Integer.class, context.getTenantId(), row.getId(), context.getUserId());
        if (count == null || count == 0) throw new IllegalArgumentException("仅主办律师和财务主管可下载发票");
    }

    private record InvoiceFile(String caseId, String status, boolean active) {}
}
