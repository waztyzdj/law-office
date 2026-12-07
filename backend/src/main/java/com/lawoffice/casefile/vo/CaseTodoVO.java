package com.lawoffice.casefile.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** 案件待办/已办摘要，申请和个人分配确认通过 requestType 与 requestId 定位，阶段和收款保留原导航。 */
@Getter @Setter
public class CaseTodoVO {
    private String id;
    private String caseId;
    private String caseNo;
    private String caseTitle;
    private String stageCode;
    private String requestType;
    private String requestId;
    private String submitterName;
    private String status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime submittedAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime reviewedAt;
}
