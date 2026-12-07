package com.lawoffice.casefile.constant;

import java.util.Map;
import java.util.Set;

/** 办案记录字段和附件约束，与建表脚本及前端校验保持一致。 */
public final class CaseWorkRecordRules {
    private CaseWorkRecordRules() {}
    public static final String FILE_PURPOSE = "work_record";
    public static final String OP_CREATE = "work_record_create", OP_EDIT = "work_record_edit", OP_DELETE = "work_record_delete";
    public static final int CONTENT_MAX_LENGTH = 5000;
    public static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    public static final Map<String, Set<String>> FILE_MIME_TYPES = Map.of(
            "pdf", Set.of("application/pdf"),
            "doc", Set.of("application/msword"),
            "docx", Set.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            "xls", Set.of("application/vnd.ms-excel"),
            "xlsx", Set.of("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            "png", Set.of("image/png"),
            "jpg", Set.of("image/jpeg"),
            "jpeg", Set.of("image/jpeg"));
}
