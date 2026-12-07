package com.lawoffice.document.dto;

public record OnlyOfficeDownloadContext(
        String fileId,
        String tenantId,
        String username,
        String userId) {
}
