package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseFileService;
import com.lawoffice.casefile.service.ICaseNumberService;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.entity.SysFileRelation;
import com.lawoffice.system.mapper.SysFileRelationMapper;
import com.lawoffice.system.req.FileUploadReq;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.vo.FileUploadVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.InputStream;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CaseFileServiceImpl implements ICaseFileService {
    private final ICaseAccessService access;
    private final ISysFilesService files;
    private final SysFileRelationMapper relations;
    private final IUserService users;
    private final ICaseNumberService numbers;

    @Transactional(rollbackFor=Exception.class)
    public FileUploadVO upload(String caseId,MultipartFile file,FileUploadReq req,RequestContext ctx) {
        CaseRecord row=access.require(caseId,ctx,true,null);
        if (req == null) req = new FileUploadReq();
        String purpose=req.getBizPurpose();
        if (purpose==null) purpose="other";
        if (com.lawoffice.casefile.constant.CaseWorkRecordRules.FILE_PURPOSE.equals(purpose))
            throw new IllegalArgumentException("办案材料请通过办案记录保存，不能单独上传");
        if (!CaseRules.FILE_PURPOSES.contains(purpose))
            throw new IllegalArgumentException("附件用途不合法");
        requireCanMaintain(row,purpose,ctx);
        if (file==null || file.isEmpty() || file.getSize()>20L*1024*1024)
            throw new IllegalArgumentException("附件不能为空且不能超过20MB");
        req.setBizPurpose(purpose);
        req.setBizType(CaseRules.BIZ_TYPE);
        req.setBizId(row.getId());
        String fileNo=numbers.allocateFileNumber(row,purpose);
        FileUploadVO uploaded=files.uploadFile(ctx.getUsername(),file,req);
        numbers.assignFileNumber(row,uploaded,fileNo);
        return uploaded;
    }

    public List<FileUploadVO> list(String caseId,RequestContext ctx) {
        access.require(caseId,ctx,false,null);
        return files.listFilesByBiz(CaseRules.BIZ_TYPE,caseId).stream()
                .filter(file -> !CaseRules.INVOICE_FILE_PURPOSE.equals(file.getBizPurpose())).toList();
    }

    @Transactional(rollbackFor=Exception.class)
    public void unbind(String relationId,RequestContext ctx) {
        SysFileRelation relation=relations.selectOne(new QueryWrapper<SysFileRelation>()
                .eq("id",relationId).eq("tenant_id",ctx.getTenantId()).eq("biz_type",CaseRules.BIZ_TYPE)
                .eq("delete_flag",0));
        if (relation==null) throw new IllegalArgumentException("案件附件不存在");
        CaseRecord row=access.require(relation.getBizId(),ctx,true,null);
        if (com.lawoffice.casefile.constant.CaseWorkRecordRules.FILE_PURPOSE.equals(relation.getBizPurpose()))
            throw new IllegalArgumentException("办案材料仅可通过本人办案记录维护");
        if (CaseRules.CONTRACT_FILE_PURPOSE.equals(relation.getBizPurpose()))
            throw new IllegalArgumentException("合同文件请通过合同业务维护，不能作为结案材料移除");
        if (CaseRules.INVOICE_FILE_PURPOSE.equals(relation.getBizPurpose()))
            throw new IllegalArgumentException("发票文件请通过发票业务维护，不能作为案件附件移除");
        requireCanMaintain(row,relation.getBizPurpose(),ctx);
        files.unbindFile(ctx.getUsername(),relationId);
    }

    @Override
    public boolean canEditClosureMaterials(CaseRecord row,RequestContext ctx) {
        if (!CaseRules.CLOSURE_EDITABLE_STATUSES.contains(row.getCaseStatus())
                || users.getUserPermissionsInCurrentTenant(ctx.getUserId()).stream()
                .noneMatch(permission -> CaseRules.EDIT.equals(permission.getPerms()))) return false;
        try { access.requireHandler(row,ctx);return true; }
        catch (IllegalArgumentException deniedHandler) { return false; }
    }

    /** 结案分类只允许在提交前维护；其他附件保留原来的草稿和办理中边界。 */
    private void requireCanMaintain(CaseRecord row,String purpose,RequestContext ctx) {
        if (purpose!=null && CaseRules.CLOSURE_FILE_PURPOSES.contains(purpose)) {
            if (!canEditClosureMaterials(row,ctx))
                throw new IllegalArgumentException("仅本案主办律师可在结案提交前维护材料");
            return;
        }
        access.requireHandler(row,ctx);
        if (!Set.of(CaseRules.DRAFT,CaseRules.PROCESSING).contains(row.getCaseStatus()))
            throw new IllegalArgumentException("当前案件状态不允许维护附件");
    }

    public FileUploadVO requireFile(String fileId,RequestContext ctx) {
        FileUploadVO file=files.getFileById(fileId);
        List<SysFileRelation> activeRelations=relations.selectList(new QueryWrapper<SysFileRelation>()
                .eq("file_id",fileId).eq("tenant_id",ctx.getTenantId())
                .eq("biz_type",CaseRules.BIZ_TYPE).eq("delete_flag",0)
                .orderByAsc("create_time"));
        for (SysFileRelation relation : activeRelations) {
            if (CaseRules.INVOICE_FILE_PURPOSE.equals(relation.getBizPurpose())) continue;
            try {
                access.require(relation.getBizId(),ctx,false,null);
                file.setBizType(relation.getBizType());
                file.setBizId(relation.getBizId());
                file.setBizPurpose(relation.getBizPurpose());
                file.setRelationId(relation.getId());
                file.setFileNo(relation.getFileNo());
                return file;
            } catch (IllegalArgumentException ignored) {
                // 文件可绑定多个案件，只要存在一个当前用户可访问的关联即可下载。
            }
        }
        throw new IllegalArgumentException("案件附件不存在或无权访问");
    }

    public InputStream download(String fileId,RequestContext ctx) {
        requireFile(fileId,ctx);
        return files.downloadFileContent(fileId,ctx);
    }
}

