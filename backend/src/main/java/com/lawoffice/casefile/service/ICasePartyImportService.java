package com.lawoffice.casefile.service;

import com.lawoffice.framework.dto.RequestContext;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public interface ICasePartyImportService {

    /** 校验导入模板和全部数据后，以单个事务追加到指定草稿。 */
    void importFile(String caseId, Long revision, MultipartFile file, RequestContext context);

    /** 输出不包含任何业务数据的空白导入模板。 */
    void downloadTemplate(HttpServletResponse response) throws IOException;
}
