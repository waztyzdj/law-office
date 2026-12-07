package com.lawoffice.document.service;

import com.lawoffice.framework.dto.RequestContext;

/** 业务附件在常规可见权限之外附加的内容获取限制，覆盖下载和预览。 */
public interface IBusinessFileContentPolicy {
    /**
     * 校验当前用户是否已经满足业务文件的获取条件；非本业务文件直接放行。
     * @param fileId 当前租户中的文件ID
     * @param context 当前请求用户与租户
     */
    void requireContentAccess(String fileId, RequestContext context);
}
