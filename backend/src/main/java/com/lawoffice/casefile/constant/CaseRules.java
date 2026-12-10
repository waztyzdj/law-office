package com.lawoffice.casefile.constant;

import java.util.Set;
import java.util.Map;
import java.util.LinkedHashMap;

public final class CaseRules {
    private CaseRules() {}
    public static final String DRAFT="draft", REVIEW="risk_review", PROCESSING="processing",
            CLOSING="closing", ARCHIVED="archived", CANCELED="canceled";
    public static final String INTAKE_APPROVED="intake_approved", INTAKE_REJECTED="intake_rejected",
            CONTRACT_PENDING="contract_pending", CONTRACT_APPROVED="contract_approved",
            CONTRACT_REJECTED="contract_rejected", CONTRACT_CHANGING="contract_changing",
            CONTRACT_TERMINATING="contract_terminating", CONTRACT_EFFECTIVE="contract_effective",
            CONTRACT_TERMINATED="contract_terminated", CLOSE_RISK_PENDING="close_risk_pending",
            CLOSE_FINANCE_PENDING="close_finance_pending", CLOSE_REJECTED="close_rejected",
            CLOSED_UNARCHIVED="closed_unarchived", ARCHIVE_PENDING="archive_pending";
    public static final Set<String> READ_ONLY_CASE_STATUSES=Set.of(CLOSE_FINANCE_PENDING,CLOSED_UNARCHIVED,ARCHIVE_PENDING,ARCHIVED);
    public static final Set<String> CLOSURE_SUBMITTED_STATUSES=Set.of(CLOSE_RISK_PENDING,CLOSE_REJECTED);
    public static boolean isReadOnlyCaseStatus(String status) {
        return status != null && READ_ONLY_CASE_STATUSES.contains(status);
    }
    public static boolean hasSubmittedClosure(String status) {
        return status != null && CLOSURE_SUBMITTED_STATUSES.contains(status);
    }
    public static final String STAGE_INTAKE="intake", STAGE_CONTRACT="contract",
            STAGE_CLOSING="closing", STAGE_ARCHIVE="archive";
    public static final Set<String> STAGES=Set.of(STAGE_INTAKE,STAGE_CONTRACT,STAGE_CLOSING,STAGE_ARCHIVE);
    public static final String ACTION_EDIT_DRAFT="edit_draft", ACTION_INTAKE_COLLECT="intake_collect",
            ACTION_INTAKE_SUBMIT="intake_submit", ACTION_INTAKE_WITHDRAW="intake_withdraw",
            ACTION_INTAKE_APPROVE="intake_approve", ACTION_INTAKE_REJECT="intake_reject",
            ACTION_RISK_OPINION_SAVE="risk_opinion_save", ACTION_FINANCE_OPINION_SAVE="finance_opinion_save",
            ACTION_CONTRACT_APPLY="contract_apply", ACTION_LETTER_APPLY="letter_apply",
            ACTION_CLOSURE_APPLY="closure_apply", ACTION_CONTRACT_SUBMIT="contract_submit",
            ACTION_CONTRACT_WITHDRAW="contract_withdraw", ACTION_INVOICE_APPLY="invoice_apply",
            ACTION_INVOICE_ISSUE_INFO_UPDATE="invoice_issue_info_update",
            ACTION_RECEIPT_RECORD="receipt_record", ACTION_CLOSURE_SUBMIT="closure_submit",
            ACTION_CLOSURE_WITHDRAW="closure_withdraw", ACTION_ARCHIVE_SUBMIT="archive_submit",
            ACTION_CONTRACT_UPLOAD_PRELIMINARY="contract_upload_preliminary",
            ACTION_CONTRACT_UPLOAD_FORMAL="contract_upload_formal", ACTION_CONTRACT_APPROVE="contract_approve",
            ACTION_CONTRACT_REJECT="contract_reject",
            ACTION_CLOSURE_APPROVE="closure_approve", ACTION_CLOSURE_REJECT="closure_reject",
            ACTION_CASE_EXPORT="case_export", ACTION_CASE_CANCEL="case_cancel";
    public static final Map<String,String> ACTION_TITLES;
    static {
        Map<String,String> titles = new LinkedHashMap<>();
        titles.put(ACTION_EDIT_DRAFT, "编辑草稿");
        titles.put(ACTION_INTAKE_COLLECT, "收案");
        titles.put(ACTION_INTAKE_SUBMIT, "提交风控审核");
        titles.put(ACTION_INTAKE_WITHDRAW, "撤销风控审核");
        titles.put(ACTION_INTAKE_APPROVE, "风控审核通过");
        titles.put(ACTION_INTAKE_REJECT, "风控审核退回");
        titles.put(ACTION_RISK_OPINION_SAVE, "填写风控意见");
        titles.put(ACTION_FINANCE_OPINION_SAVE, "填写财务意见");
        titles.put(ACTION_CONTRACT_APPLY, "申请合同");
        titles.put(ACTION_LETTER_APPLY, "申请函件");
        titles.put(ACTION_CLOSURE_APPLY, "申请结案");
        titles.put(ACTION_CONTRACT_SUBMIT, "合同提交");
        titles.put(ACTION_CONTRACT_WITHDRAW, "撤销合同");
        titles.put(ACTION_CONTRACT_UPLOAD_PRELIMINARY, "上传预审合同");
        titles.put(ACTION_CONTRACT_UPLOAD_FORMAL, "上传正式合同");
        titles.put(ACTION_CONTRACT_APPROVE, "合同审核通过");
        titles.put(ACTION_CONTRACT_REJECT, "合同审核退回");
        titles.put(ACTION_INVOICE_APPLY, "申请发票");
        titles.put(ACTION_INVOICE_ISSUE_INFO_UPDATE, "登记/更正发票开票信息");
        titles.put(ACTION_RECEIPT_RECORD, "费用收取");
        titles.put(ACTION_CLOSURE_SUBMIT, "结案提交");
        titles.put(ACTION_CLOSURE_WITHDRAW, "撤销结案");
        titles.put(ACTION_CLOSURE_APPROVE, "结案审核通过");
        titles.put(ACTION_CLOSURE_REJECT, "结案审核不通过");
        titles.put(ACTION_ARCHIVE_SUBMIT, "卷宗归档提交");
        titles.put(ACTION_CASE_EXPORT, "案件导出");
        titles.put(ACTION_CASE_CANCEL, "案件作废");
        ACTION_TITLES = Map.copyOf(titles);
    }
    public static final String ENABLED="enabled", DISABLED="disabled";
    public static final String LEAD="lead_lawyer", CO="co_lawyer", ASSIST="legal_assistant",
            SALES="business_manager", SOURCE="source_provider";
    public static final Set<String> LAWYERS=Set.of(LEAD, CO, ASSIST);
    public static final Set<String> MEMBERS=Set.of(LEAD, CO, ASSIST, SALES, SOURCE);
    public static final int MAX_MEMBERS = 200;
    public static final Set<String> PARTY_ROLES=Set.of("entrusting","relative_opponent","interested_party","criminal_suspect");
    public static final Set<String> PARTY_TYPES=Set.of("person","company","government","social_org_other");
    public static final Set<String> CRIMINAL_TYPES=Set.of("defense","victim_representation","civil_victim","civil_defendant");
    public static final String PROJECT="non_litigation_project";
    public static final String PUBLIC_SOURCE="public", PERSONAL_SOURCE="personal";
    public static final Set<String> CAUSES=Set.of("civil","criminal","arbitration","administrative");
    public static final String VIEW="case:view", EDIT="case:edit";
    public static final String ROLE_RISK="fengkong", ROLE_FINANCE_NAME="财务主管";
    public static final String OPINION_RISK="risk", OPINION_FINANCE="finance";
    public static final String REVIEW_APPROVE="approve", REVIEW_REJECT="reject";
    public static final String BIZ_TYPE_RISK_REVIEW="case_risk_review";
    public static final String BIZ_TYPE_CONTRACT_REVIEW="case_contract_review";
    public static final String CONTRACT_PRELIMINARY="preliminary", CONTRACT_FORMAL="formal";
    public static final String CONTRACT_FILE_PURPOSE="contract";
    public static final String INVOICE_FILE_PURPOSE="invoice";
    public static final String CONTRACT_FILE_PREFIX="HT", CLOSURE_FILE_PREFIX="JA", OTHER_FILE_PREFIX="FJ";
    public static final Set<String> INTAKE_STAGES=Set.of("pre_litigation_preservation","arbitration","jurisdiction_objection",
            "first_instance","second_instance","protest","litigation_preservation","execution",
            "retrial","civil_supervision","execution_objection","special_procedure");
    public static final Set<String> FEE_METHODS=Set.of("one_time","annual","installment","hourly","per_item","risk_agency","semi_risk_agency","other");
    public static final Set<String> BID_STATUSES=Set.of("won","bidding","lost");
    public static final String CAUSE_VIEW="case:cause:view", CAUSE_EDIT="case:cause:edit";
    public static final String PROJECT_TYPE_VIEW="case:project-type:view", PROJECT_TYPE_EDIT="case:project-type:edit";
    public static final String BIZ_TYPE=com.lawoffice.system.constant.SysFileConstants.CASE_ATTACHMENT_BIZ_TYPE;
    public static final Set<String> CLOSURE_FILE_PURPOSES=Set.of("closure_fee_receipt","closure_main_material",
            "closure_result_document","closure_report","closure_form","closure_other");
    public static final Set<String> CLOSURE_EDITABLE_STATUSES=Set.of(CONTRACT_APPROVED,CONTRACT_EFFECTIVE,
            CONTRACT_TERMINATED,CLOSE_REJECTED,PROCESSING,CLOSING);
    public static final Set<String> FILE_PURPOSES=Set.of("conflict_waiver","other","party_import","contract",
            "closure_fee_receipt","closure_main_material","closure_result_document","closure_report","closure_form","closure_other");
}
