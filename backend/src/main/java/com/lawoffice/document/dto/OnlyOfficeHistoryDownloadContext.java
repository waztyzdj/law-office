package com.lawoffice.document.dto;

public record OnlyOfficeHistoryDownloadContext(
        String versionId,
        String tenantId,
        String username,
        String userId) {
}
