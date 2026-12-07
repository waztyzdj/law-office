package com.lawoffice.casefile.constant;

import java.util.Set;
import static com.lawoffice.casefile.constant.CaseRules.*;

/** 只读兼容旧案件摘要；已保存的真实阶段实例始终优先，作废不能推断任何阶段已通过。 */
public final class CaseStageStatuses {
    private CaseStageStatuses() {}

    public static String derive(String status,String code,String currentStage) {
        if (CANCELED.equals(status)) return code.equals(currentStage) ? "canceled" : "not_started";
        if (STAGE_INTAKE.equals(code)) {
            if(DRAFT.equals(status))return "draft";if(REVIEW.equals(status))return "pending";
            if(INTAKE_REJECTED.equals(status))return "rejected";return "approved";
        }
        if (STAGE_CONTRACT.equals(code)) {
            if(Set.of(DRAFT,REVIEW,INTAKE_REJECTED,INTAKE_APPROVED).contains(status))return "not_started";
            if(CONTRACT_PENDING.equals(status))return "pending";if(CONTRACT_REJECTED.equals(status))return "rejected";return "approved";
        }
        if (STAGE_CLOSING.equals(code)) {
            if(CLOSE_RISK_PENDING.equals(status))return "pending";
            if(CLOSE_FINANCE_PENDING.equals(status))return "approved";
            if(CLOSE_REJECTED.equals(status))return "rejected";
            if(Set.of(CLOSED_UNARCHIVED,ARCHIVE_PENDING,ARCHIVED).contains(status))return "approved";return "not_started";
        }
        if(CLOSE_FINANCE_PENDING.equals(status)||CLOSED_UNARCHIVED.equals(status))return "draft";
        if(ARCHIVE_PENDING.equals(status))return "pending";if(ARCHIVED.equals(status))return "approved";return "not_started";
    }
}
