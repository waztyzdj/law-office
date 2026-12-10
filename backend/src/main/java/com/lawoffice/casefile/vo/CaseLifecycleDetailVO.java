package com.lawoffice.casefile.vo;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
import java.util.List;

@Getter @Setter
public class CaseLifecycleDetailVO {
    private String caseId;
    private String caseStatus;
    private String currentStage;
    private Long revision;
    private List<Stage> stages;
    private List<ActionOption> actions;
    private List<ActionRecord> actionRecords;
    private Opinion riskOpinion;
    private Opinion financeOpinion;
    private boolean canReviewIntake;
    private boolean canReviewClosure;
    private boolean canEditRiskOpinion;
    private boolean canEditFinanceOpinion;
    private boolean canEditClosureMaterials;
    private boolean canViewOperationLog;
    private String lawyerInsight;

    @Getter @Setter
    public static class Stage {
        private String stageCode;
        private String stageStatus;
        private Integer attemptNo;
        private String reviewComment;
        private LocalDateTime submittedAt;
        private LocalDateTime reviewedAt;
    }

    @Getter @Setter
    public static class ActionOption {
        private String actionCode;
        private String title;
        private boolean enabled;
    }

    @Getter @Setter
    public static class ActionRecord {
        private String actionCode;
        private String actionStatus;
        /** 关联的本案财务流水类型，未关联有效流水时为空。 */
        private String transactionType;
        private String stageCode;
        private String operatorName;
        private LocalDateTime operatedAt;
        private String remark;
    }

    @Getter @Setter
    public static class Opinion {
        private String opinion;
        private String name;
        private LocalDateTime time;
    }
}
