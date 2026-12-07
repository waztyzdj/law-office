package com.lawoffice.casefile.service;

import com.lawoffice.casefile.entity.CaseWorkRecord;
import com.lawoffice.casefile.req.CaseWorkRecordRequest;
import com.lawoffice.casefile.vo.CaseWorkRecordVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.framework.service.IBaseService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ICaseWorkRecordService extends IBaseService<CaseWorkRecord, CaseWorkRecordVO> {
    /** 查询可见案件的办案记录、材料及当前用户的维护能力。 */
    CaseWorkRecordVO.Detail listForCase(String caseId, RequestContext context);

    /** 当前办理人新增或修改本人记录，并在同一事务中同步材料；使用记录独立版本。 */
    CaseWorkRecordVO saveRecord(CaseWorkRecordRequest.Save request, List<MultipartFile> files, RequestContext context);

    /** 当前办理人按独立版本软删除本人记录，并解绑其材料，不删除共享文件实体。 */
    void deleteRecord(CaseWorkRecordRequest.Delete request, RequestContext context);
}
