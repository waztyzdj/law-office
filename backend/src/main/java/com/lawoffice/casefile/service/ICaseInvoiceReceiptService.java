package com.lawoffice.casefile.service;

import com.lawoffice.casefile.entity.CaseInvoice;
import com.lawoffice.casefile.vo.CaseInvoiceOptionsVO;
import com.lawoffice.framework.dto.RequestContext;
import java.math.BigDecimal;
import java.util.List;

/** 发票申请的收费选择与审核通过后的收费关联。 */
public interface ICaseInvoiceReceiptService {
    /** 查询当前租户案件中已生效且尚未关联发票的收费。 */
    List<CaseInvoiceOptionsVO.Receipt> available(String caseId, RequestContext context);

    /** 查询可供指定发票使用的收费，并保留该申请自身已预占的收费。 */
    List<CaseInvoiceOptionsVO.Receipt> availableForInvoice(String caseId, String invoiceId, RequestContext context);

    /** 在发票写事务及案件锁保护下以当前读校验收费可用性，保存选择快照并返回合计金额。 */
    BigDecimal select(CaseInvoice invoice, List<String> receiptIds, RequestContext context);

    /** 返回收费选择快照，历史空数据返回空列表。 */
    List<String> selected(CaseInvoice invoice);

    /** 在发票审核事务及案件锁保护下关联所选收费，任一收费冲突均使整笔审核回滚。 */
    void bindApproved(CaseInvoice invoice, RequestContext context);
}
