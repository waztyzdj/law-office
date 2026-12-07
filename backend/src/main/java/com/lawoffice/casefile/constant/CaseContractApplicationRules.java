package com.lawoffice.casefile.constant;

import java.util.Set;

/** 合同获取申请的稳定业务取值，与案件合同申请建表脚本一致。 */
public final class CaseContractApplicationRules {
    private CaseContractApplicationRules() {}
    public static final String PICKUP="pickup", EXPRESS="express";
    public static final String RELATED_TYPE="contract_application";
    public static final Set<String> DELIVERY_METHODS=Set.of(PICKUP, EXPRESS);
    public static final Set<String> APPROVED_STATUSES=Set.of("approved", "effective", "terminated");
}
