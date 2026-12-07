package com.lawoffice.casefile.service;

import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.req.FileUploadReq;
import com.lawoffice.system.vo.FileUploadVO;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

public interface ICaseFileService {
    /** 当前用户上传并关联案件文件。 */
    FileUploadVO upload(String caseId, MultipartFile file, FileUploadReq req, RequestContext ctx);
    /** 查询案件附件。 */
    List<FileUploadVO> list(String caseId, RequestContext ctx);
    /** 仅解绑属于可访问案件的文件关系。 */
    void unbind(String relationId, RequestContext ctx);
    /** 结案提交前，具备案件编辑权限的办理人员或当前租户管理员可维护可选材料和心得。 */
    boolean canEditClosureMaterials(CaseRecord row, RequestContext ctx);
    /** 校验文件可访问并返回文件元数据。 */
    FileUploadVO requireFile(String fileId, RequestContext ctx);
    /** 以流方式下载已授权案件文件。 */
    java.io.InputStream download(String fileId, RequestContext ctx);
}
