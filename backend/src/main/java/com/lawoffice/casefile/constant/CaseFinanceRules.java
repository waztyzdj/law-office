package com.lawoffice.casefile.constant;

import java.util.Set;

/** 案件费用收取协议及持久化取值。 */
public final class CaseFinanceRules {
    private CaseFinanceRules() {}

    public static final String RECEIPT="receipt", REFUND="refund", INVOICE_REFUND="invoice_refund",
            INVOICE_VOID="invoice_void", RESERVE_PAYMENT="reserve_payment", ALLOCATION_PAYMENT="allocation_payment",
            PENDING="pending", CONFIRMED="confirmed",
            APPROVED="approved", REJECTED="rejected", COMPLETED="completed";
    public static final String SETTLEMENT_PENDING="pending", SETTLEMENT_COMPLETED="completed", SETTLEMENT_CANCELED="canceled";
    public static final String INVOICE_ISSUED="issued", INVOICE_UNISSUED="unissued";
    public static final Set<String> ADJUSTMENT_TYPES = Set.of(REFUND, INVOICE_VOID, INVOICE_REFUND);
    public static final Set<String> ALL_SUBMIT_TYPES = Set.of(RECEIPT, REFUND, INVOICE_VOID, INVOICE_REFUND);
    public static final String LAWYER_FEE="lawyer_fee", TASK_STAGE="receipt",
            ACTION_CONFIRM="receipt_confirm", RELATED_TYPE="finance_transaction", BIZ_TYPE="case_receipt";
    public static final Set<String> SUBMIT_STATUSES=Set.of(CaseRules.CONTRACT_APPROVED,
            CaseRules.CONTRACT_EFFECTIVE,CaseRules.CONTRACT_TERMINATED,CaseRules.CLOSING,CaseRules.CLOSE_REJECTED);
}
