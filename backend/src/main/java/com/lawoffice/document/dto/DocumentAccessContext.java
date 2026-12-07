package com.lawoffice.document.dto;

import com.lawoffice.framework.dto.RequestContext;

import java.util.List;

/**
 * 文档中心当前访问用户上下文。
 */
public record DocumentAccessContext(
        String username,
        String userId,
        String tenantId,
        List<String> departIds,
        List<String> roleIds,
        DocumentRequestCache cache) {

    public RequestContext toRequestContext() {
        return RequestContext.builder().username(username).userId(userId).tenantId(tenantId).build();
    }
}
