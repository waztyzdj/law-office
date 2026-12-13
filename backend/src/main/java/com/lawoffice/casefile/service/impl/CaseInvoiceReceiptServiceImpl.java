package com.lawoffice.casefile.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lawoffice.casefile.entity.CaseInvoice;
import com.lawoffice.casefile.service.ICaseInvoiceReceiptService;
import com.lawoffice.casefile.vo.CaseInvoiceOptionsVO;
import com.lawoffice.framework.dto.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CaseInvoiceReceiptServiceImpl implements ICaseInvoiceReceiptService {
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {};
    private static final String ELIGIBLE_RECEIPT = """
            t.tenant_id=:tenantId AND t.case_id=:caseId AND t.transaction_type='receipt' AND t.delete_flag=0
              AND (t.invoice_id IS NULL OR t.invoice_id='')
              AND ((t.approval_status='approved' AND t.settlement_status='completed')
                OR (t.settlement_status IS NULL AND t.transaction_status='confirmed'))
            """;
    private static final String PENDING_RESERVATION = """
            SELECT 1 FROM case_invoice ci
            WHERE ci.tenant_id=:tenantId AND ci.case_id=:caseId AND ci.invoice_status='pending'
              AND ci.delete_flag=0 AND (:invoiceId IS NULL OR ci.id<>:invoiceId)
              AND JSON_CONTAINS(IF(JSON_VALID(ci.receipt_ids),ci.receipt_ids,'[]'),JSON_QUOTE(t.id))
            """;
    private static final String AVAILABLE = ELIGIBLE_RECEIPT + " AND NOT EXISTS (" + PENDING_RESERVATION + ")";
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    @Override
    public List<CaseInvoiceOptionsVO.Receipt> available(String caseId, RequestContext context) {
        return available(caseId, null, context);
    }

    @Override
    public List<CaseInvoiceOptionsVO.Receipt> availableForInvoice(String caseId, String invoiceId,
                                                                   RequestContext context) {
        return available(caseId, invoiceId, context);
    }

    private List<CaseInvoiceOptionsVO.Receipt> available(String caseId, String invoiceId, RequestContext context) {
        return new NamedParameterJdbcTemplate(jdbc).query("""
                SELECT t.id,t.amount,t.counterparty_name,t.occurred_at FROM case_finance_transaction t WHERE
                """ + AVAILABLE + " ORDER BY t.occurred_at DESC,t.id", parameters(caseId, invoiceId, context), (rs, index) ->
                new CaseInvoiceOptionsVO.Receipt(rs.getString("id"), rs.getBigDecimal("amount"),
                        rs.getString("counterparty_name"), rs.getObject("occurred_at", LocalDateTime.class)));
    }

    @Override
    public BigDecimal select(CaseInvoice invoice, List<String> receiptIds, RequestContext context) {
        List<String> ids = receiptIds == null ? List.of() : receiptIds;
        if (ids.size() > 100 || ids.stream().anyMatch(id -> !StringUtils.hasText(id) || id.length() > 64)
                || new HashSet<>(ids).size() != ids.size()) {
            throw new IllegalArgumentException("关联收费不能为空、重复或超过100条");
        }
        if (!ids.isEmpty() && !Boolean.TRUE.equals(invoice.getPaid())) {
            throw new IllegalArgumentException("选择已缴款后才可关联收费");
        }
        BigDecimal selectedAmount = BigDecimal.ZERO.setScale(2);
        if (!ids.isEmpty()) {
            // 等待案件锁前可能已建立快照，收费及其他申请占用均需当前读。
            List<BigDecimal> amounts = new NamedParameterJdbcTemplate(jdbc).query(
                    "SELECT t.amount FROM case_finance_transaction t WHERE " + ELIGIBLE_RECEIPT
                            + " AND NOT EXISTS (" + PENDING_RESERVATION + " FOR UPDATE)"
                            + " AND t.id IN (:ids) ORDER BY t.id FOR UPDATE",
                    parameters(invoice.getCaseId(), invoice.getId(), context).addValue("ids", ids),
                    (rs, index) -> rs.getBigDecimal("amount"));
            if (amounts.size() != ids.size()) {
                throw new IllegalArgumentException("所选收费已关联发票、未生效或不属于本案，请重新选择");
            }
            selectedAmount = amounts.stream().reduce(selectedAmount, BigDecimal::add);
            if (selectedAmount.signum() <= 0) {
                throw new IllegalArgumentException("所选收费金额必须大于0");
            }
        }
        try {
            invoice.setReceiptIds(json.writeValueAsString(ids));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("收费选择保存失败", exception);
        }
        return selectedAmount;
    }

    @Override
    public List<String> selected(CaseInvoice invoice) {
        if (!StringUtils.hasText(invoice.getReceiptIds())) return List.of();
        try {
            return json.readValue(invoice.getReceiptIds(), STRING_LIST);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("收费选择数据无效", exception);
        }
    }

    @Override
    public void bindApproved(CaseInvoice invoice, RequestContext context) {
        List<String> ids = selected(invoice);
        if (ids.isEmpty()) return;
        int updated = new NamedParameterJdbcTemplate(jdbc).update("""
                UPDATE case_finance_transaction t SET invoice_id=:invoiceId,invoice_status='issued',
                  update_by=:operator,update_time=:updatedAt WHERE
                """ + AVAILABLE + " AND t.id IN (:ids)", parameters(invoice.getCaseId(), invoice.getId(), context)
                .addValue("invoiceId", invoice.getId()).addValue("ids", ids)
                .addValue("operator", context.getUsername()).addValue("updatedAt", LocalDateTime.now()));
        if (updated != ids.size()) {
            throw new IllegalArgumentException("所选收费已关联发票或状态已变更，请刷新后重新选择");
        }
    }

    /** 显式限定租户与案件，防止跨租户或跨案件关联收费。 */
    private MapSqlParameterSource parameters(String caseId, String invoiceId, RequestContext context) {
        return new MapSqlParameterSource().addValue("tenantId", context.getTenantId()).addValue("caseId", caseId)
                .addValue("invoiceId", invoiceId);
    }
}
