package com.lawoffice.casefile.constant;

import java.util.Set;
import java.util.List;
import java.util.Map;

/** 函件申请在成案通过后的办理阶段开放，类型编码由申请表单提供并保留快照。 */
public final class CaseLetterRules {
    private CaseLetterRules() {}
    public static final String RELATED_TYPE="letter_application";
    public static final String PICKUP="pickup", EXPRESS="express", OTHER="其他";
    public static final Set<String> DELIVERY_METHODS=Set.of(PICKUP,EXPRESS);
    public static final Set<String> CASE_STAGES=Set.of("investigation","prosecution","first_instance","second_instance",
            "protest","appeal","retrial","execution");
    /** 字典中文值作为类型快照；组内按截图顺序定义必填字段，其他类型走自定义内容。 */
    public static final Map<String,List<String>> CONTENT_FIELDS=Map.ofEntries(
            Map.entry("委托书（担任申诉代理人）",List.of("clientName","lawFirmName","lawyerName","cause","appellant","issueDate")),
            Map.entry("委托书（担任辩护人）",List.of("clientName","lawFirmName","lawyerName","defendantName","cause","caseStage","issueDate")),
            Map.entry("委托书（担任诉讼代理人）",List.of("clientName","lawFirmName","lawyerName","cause","agencyItem","agencyAuthority","caseStage","issueDate")),
            Map.entry("律师调查专用介绍信",List.of("recipientOrganization","lawyerName","investigationMatter","issueDate","validUntil")),
            Map.entry("律所介绍信",List.of("recipientOrganization","lawyerName","peopleCount","specificMatter","validUntil","issueDate")),
            Map.entry("重新鉴定、勘验申请书",List.of("recipientOrganization","lawyerName","lawyerContact","cause","defendantName","appraisalMatter","issueDate","existingProblem")),
            Map.entry("会见函",List.of("recipientOrganization","lawyerName","cause","defendantName","issueDate")),
            Map.entry("律师事务所函(刑附民-诉讼代理人)",List.of("recipientOrganization","clientName","lawyerName","cause","partyName","issueDate")),
            Map.entry("律师事务所函(法院)",List.of("recipientOrganization","clientName","lawyerName","cause","defendantName","issueDate")),
            Map.entry("接受指定辩护函",List.of("recipientOrganization","lawyerName","cause","defendantName","issueDate")),
            Map.entry("申请会见函(国恐案)",List.of("recipientOrganization","lawyerName","meetingLocation","cause","defendantName","issueDate")),
            Map.entry("律师事务所函(公安、检察院)",List.of("recipientOrganization","clientName","lawyerName","cause","defendantName","issueDate")));
    public static final Set<String> PHONE_TYPES=Set.of("律师调查专用介绍信","律所介绍信","会见函",
            "律师事务所函(刑附民-诉讼代理人)","律师事务所函(法院)","接受指定辩护函","申请会见函(国恐案)","律师事务所函(公安、检察院)");
    public static final Map<String,Integer> CONTENT_LENGTHS=Map.ofEntries(
            Map.entry("clientName",200),Map.entry("lawFirmName",200),Map.entry("lawyerName",200),Map.entry("cause",500),
            Map.entry("appellant",200),Map.entry("defendantName",200),Map.entry("agencyItem",20),Map.entry("agencyAuthority",1000),
            Map.entry("caseStage",32),Map.entry("recipientOrganization",200),Map.entry("investigationMatter",1000),
            Map.entry("lawyerPhone",30),Map.entry("peopleCount",10),Map.entry("specificMatter",1000),Map.entry("lawyerContact",500),
            Map.entry("appraisalMatter",1000),Map.entry("existingProblem",1000),Map.entry("meetingLocation",500),Map.entry("partyName",200),
            Map.entry("customContent",2000));
    public static final Map<String,String> CONTENT_LABELS=Map.ofEntries(
            Map.entry("clientName","委托人"),Map.entry("lawFirmName","律所名称"),Map.entry("lawyerName","律师姓名"),Map.entry("cause","案由"),
            Map.entry("appellant","申诉人"),Map.entry("defendantName","被告人/犯罪嫌疑人"),Map.entry("agencyItem","第几项"),Map.entry("agencyAuthority","代理权限"),
            Map.entry("caseStage","案件阶段"),Map.entry("recipientOrganization","收函单位"),Map.entry("investigationMatter","调查事项"),
            Map.entry("issueDate","出函日期"),Map.entry("validUntil","有效期"),Map.entry("lawyerPhone","律师电话"),Map.entry("peopleCount","人数"),
            Map.entry("specificMatter","具体事宜"),Map.entry("lawyerContact","律师通讯地址或联系方式"),Map.entry("appraisalMatter","鉴定、勘验事项"),
            Map.entry("existingProblem","存在的问题"),Map.entry("meetingLocation","会见地点"),Map.entry("partyName","当事人"),Map.entry("customContent","函件内容"));
    public static final Set<String> APPLY_STATUSES=Set.of(
            CaseRules.INTAKE_APPROVED,CaseRules.PROCESSING,CaseRules.CONTRACT_PENDING,
            CaseRules.CONTRACT_APPROVED,CaseRules.CONTRACT_REJECTED,CaseRules.CONTRACT_CHANGING,
            CaseRules.CONTRACT_TERMINATING,CaseRules.CONTRACT_EFFECTIVE,CaseRules.CONTRACT_TERMINATED,
            CaseRules.CLOSING,CaseRules.CLOSE_REJECTED,CaseRules.CLOSE_RISK_PENDING,CaseRules.CLOSE_FINANCE_PENDING);
}
