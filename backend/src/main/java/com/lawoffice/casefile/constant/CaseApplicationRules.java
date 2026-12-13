package com.lawoffice.casefile.constant;

/** 案件合同、函件及发票申请的审核状态与导航协议。 */
public final class CaseApplicationRules {
    private CaseApplicationRules() {}

    public static final String PENDING="pending", APPROVED="approved", REJECTED="rejected";
    public static final String INVOICE_ISSUED="issued";
    public static final String CONTRACT_BIZ_TYPE="case_contract_application",
            LETTER_BIZ_TYPE="case_letter_application", INVOICE_BIZ_TYPE="case_invoice_application";
    public static final String REQUEST_CONTRACT="contract", REQUEST_LETTER="letter", REQUEST_INVOICE="invoice";
    public static final String CONTRACT_TASK_STAGE="contract_application",
            LETTER_TASK_STAGE="letter_application", INVOICE_TASK_STAGE="invoice_application",
            INVOICE_ALLOCATION_TASK_STAGE="invoice_allocation",
            INVOICE_ALLOCATION_ADJUSTMENT_TASK_STAGE="invoice_allocation_adjustment";
    public static final String INVOICE_ALLOCATION_RESUBMIT="invoice_allocation_resubmit";
    public static final String INVOICE_APPROVE="invoice_approve", INVOICE_REJECT="invoice_reject";
}
