package com.lawoffice.casefile.service.impl;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.constant.CaseWorkRecordRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseChangeRecord;
import com.lawoffice.casefile.entity.CaseUserRelation;
import com.lawoffice.casefile.entity.CaseWorkRecord;
import com.lawoffice.casefile.mapper.CaseUserRelationMapper;
import com.lawoffice.casefile.mapper.CaseWorkRecordMapper;
import com.lawoffice.casefile.req.CaseWorkRecordRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseChangeRecordService;
import com.lawoffice.casefile.service.ICaseNumberService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.ICaseWorkRecordService;
import com.lawoffice.casefile.vo.CaseWorkRecordVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.framework.exception.PermissionDeniedException;
import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.system.req.FileUploadReq;
import com.lawoffice.system.service.ISysFileMetadataService;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.vo.FileUploadVO;
import com.lawoffice.util.EntityFillUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 办案记录拥有独立版本；附件仍归属案件，由此服务管理其记录内归属和生命周期。 */
@Service
@RequiredArgsConstructor
public class CaseWorkRecordServiceImpl
        extends BaseServiceImpl<CaseWorkRecordMapper, CaseWorkRecord, CaseWorkRecordVO>
        implements ICaseWorkRecordService {
    private final CaseWorkRecordMapper records;
    private final CaseUserRelationMapper members;
    private final ICaseAccessService access;
    private final IUserService users;
    private final ICaseReviewAccessService operators;
    private final ISysFilesService files;
    private final ISysFileMetadataService metadata;
    private final ICaseNumberService numbers;
    private final ICaseChangeRecordService changes;

    @Override
    @Transactional(readOnly = true)
    public CaseWorkRecordVO.Detail listForCase(String caseId, RequestContext context) {
        CaseRecord caseRow = access.require(caseId, context, false, null);
        boolean canMaintain = canMaintain(caseRow, context);
        List<CaseWorkRecord> found = records.selectList(new LambdaQueryWrapper<CaseWorkRecord>()
                .eq(CaseWorkRecord::getTenantId, context.getTenantId())
                .eq(CaseWorkRecord::getCaseId, caseRow.getId()).eq(CaseWorkRecord::getDeleteFlag, 0)
                .orderByDesc(CaseWorkRecord::getWorkDate).orderByDesc(CaseWorkRecord::getCreateTime)
                .orderByDesc(CaseWorkRecord::getId));
        Map<String, FileUploadVO> materials = materials(caseRow);
        var result = new CaseWorkRecordVO.Detail();
        result.setCaseId(caseRow.getId());
        result.setCanAdd(canMaintain);
        result.setRecords(found.stream().map(row -> toVO(row, materials, canMaintain, context)).toList());
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseWorkRecordVO saveRecord(CaseWorkRecordRequest.Save request, List<MultipartFile> uploads,
                                       RequestContext context) {
        validateRequest(request);
        CaseRecord caseRow = access.require(request.caseId(), context, true, null);
        requireCanMaintain(caseRow, context);
        boolean creating = !StringUtils.hasText(request.id());
        CaseWorkRecord row = creating ? new CaseWorkRecord() : requireRecord(request.id(), context);
        if (!creating) {
            if (!caseRow.getId().equals(row.getCaseId())) throw new IllegalArgumentException("办案记录不属于当前案件");
            requireOwner(row, context);
            requireRevision(row, request.revision());
        }
        List<MultipartFile> newFiles = uploads == null ? List.of() : uploads;
        // 所有字段、归属和新文件先校验，再进行上传，减少无效请求产生的对象存储残留。
        newFiles.forEach(this::validateFile);
        Set<String> retained = validateRetained(row, request.retainedRelationIds());
        Map<String, FileUploadVO> materialMap = materials(caseRow);
        requireActiveMaterials(retained, materialMap);
        String before = creating ? null : snapshot(row);
        if (creating) {
            row.setId(IdWorker.getIdStr());
            row.setTenantId(context.getTenantId());
            row.setCaseId(caseRow.getId());
            row.setCreatorUserId(context.getUserId());
            row.setCreatorName(operators.operatorName(context));
            row.setRevision(0L);
            EntityFillUtils.fillAuditFields(row, context, true);
        } else {
            row.setRevision(row.getRevision() + 1);
            EntityFillUtils.fillAuditFields(row, context, false);
        }
        List<String> oldRelations = relationIds(row);
        List<String> nextRelations = new ArrayList<>(retained);
        for (MultipartFile file : newFiles) {
            String fileNo = numbers.allocateFileNumber(caseRow, CaseWorkRecordRules.FILE_PURPOSE);
            var uploadRequest = new FileUploadReq();
            uploadRequest.setBizType(CaseRules.BIZ_TYPE);
            uploadRequest.setBizId(caseRow.getId());
            uploadRequest.setBizPurpose(CaseWorkRecordRules.FILE_PURPOSE);
            FileUploadVO uploaded = files.uploadFile(context.getUsername(), file, uploadRequest);
            numbers.assignFileNumber(caseRow, uploaded, fileNo);
            nextRelations.add(uploaded.getRelationId());
            materialMap.put(uploaded.getRelationId(), uploaded);
        }
        row.setWorkDate(request.workDate());
        row.setContent(request.content().trim());
        row.setFileRelationIds(JSON.toJSONString(nextRelations));
        if (creating) {
            records.insert(row);
        } else if (records.update(row, updateScope(row, context).eq(CaseWorkRecord::getRevision, request.revision())) != 1) {
            throw new IllegalArgumentException("办案记录已更新，请刷新后重试");
        }
        for (String old : oldRelations) {
            if (!retained.contains(old) && materialMap.containsKey(old)) files.unbindFile(context.getUsername(), old);
        }
        audit(row, creating ? CaseWorkRecordRules.OP_CREATE : CaseWorkRecordRules.OP_EDIT, before, snapshot(row), context);
        return toVO(row, materialMap, true, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRecord(CaseWorkRecordRequest.Delete request, RequestContext context) {
        if (request == null || !StringUtils.hasText(request.id()) || request.revision() == null || request.revision() < 0)
            throw new IllegalArgumentException("请选择办案记录并提供有效版本");
        CaseWorkRecord initial = requireRecord(request.id(), context);
        CaseRecord caseRow = access.require(initial.getCaseId(), context, true, null);
        requireCanMaintain(caseRow, context);
        // 同案写操作都锁定案件，再重读记录，避免编辑与删除并发覆盖或重复解绑。
        CaseWorkRecord row = requireRecord(request.id(), context);
        requireOwner(row, context);
        requireRevision(row, request.revision());
        Map<String, FileUploadVO> materialMap = materials(caseRow);
        String before = snapshot(row);
        EntityFillUtils.fillDeleteFields(row, context.getUsername());
        row.setRevision(row.getRevision() + 1);
        if (records.update(row, updateScope(row, context).eq(CaseWorkRecord::getRevision, request.revision())) != 1)
            throw new IllegalArgumentException("办案记录已更新，请刷新后重试");
        for (String relationId : relationIds(row)) {
            if (materialMap.containsKey(relationId)) files.unbindFile(context.getUsername(), relationId);
        }
        audit(row, CaseWorkRecordRules.OP_DELETE, before, null, context);
    }

    /** 按当前租户定位有效记录，不能凭记录ID跨租户操作。 */
    private CaseWorkRecord requireRecord(String id, RequestContext context) {
        CaseWorkRecord row = records.selectOne(new LambdaQueryWrapper<CaseWorkRecord>()
                .eq(CaseWorkRecord::getId, id).eq(CaseWorkRecord::getTenantId, context.getTenantId())
                .eq(CaseWorkRecord::getDeleteFlag, 0));
        if (row == null) throw new IllegalArgumentException("办案记录不存在或无权访问");
        return row;
    }

    /** 管理员和案件创建人没有隐含写权；必须仍是本案主办、协办律师或律助。 */
    private void requireCanMaintain(CaseRecord caseRow, RequestContext context) {
        if (CaseRules.isReadOnlyCaseStatus(caseRow.getCaseStatus()))
            throw new IllegalArgumentException("结案审核通过后案件进入归档只读阶段，不能维护办案记录");
        boolean edit = users.getUserPermissionsInCurrentTenant(context.getUserId()).stream()
                .anyMatch(permission -> CaseRules.EDIT.equals(permission.getPerms()));
        if (!edit) throw new PermissionDeniedException("缺少案件编辑权限", CaseRules.EDIT);
        long count = members.selectCount(new LambdaQueryWrapper<CaseUserRelation>()
                .eq(CaseUserRelation::getTenantId, context.getTenantId()).eq(CaseUserRelation::getCaseId, caseRow.getId())
                .eq(CaseUserRelation::getUserId, context.getUserId()).eq(CaseUserRelation::getDeleteFlag, 0)
                .in(CaseUserRelation::getRelationType, CaseRules.LAWYERS));
        if (count == 0) throw new PermissionDeniedException("仅当前案件办理律师或律助可维护办案记录", CaseRules.EDIT);
    }

    /** 能力字段与写入校验共用同一规则，不向可见但只读的用户展示维护按钮。 */
    private boolean canMaintain(CaseRecord row, RequestContext context) {
        if (CaseRules.isReadOnlyCaseStatus(row.getCaseStatus())) return false;
        try { requireCanMaintain(row, context); return true; }
        catch (PermissionDeniedException denied) { return false; }
    }

    /** 本人校验使用不可由客户端覆盖的用户ID，管理员不豁免。 */
    private void requireOwner(CaseWorkRecord row, RequestContext context) {
        if (!Objects.equals(context.getUserId(), row.getCreatorUserId()))
            throw new PermissionDeniedException("仅办案记录创建本人可修改或删除", CaseRules.EDIT);
    }

    /** 独立版本不修改案件版本，拒绝同一记录的过期保存和删除。 */
    private void requireRevision(CaseWorkRecord row, Long revision) {
        if (revision == null || !revision.equals(row.getRevision()))
            throw new IllegalArgumentException("办案记录已更新，请刷新后重试");
    }

    /** 写入条件显式包含租户、所有者和逻辑删除边界，避免检查后归属变化。 */
    private LambdaUpdateWrapper<CaseWorkRecord> updateScope(CaseWorkRecord row, RequestContext context) {
        return new LambdaUpdateWrapper<CaseWorkRecord>().eq(CaseWorkRecord::getId, row.getId())
                .eq(CaseWorkRecord::getTenantId, context.getTenantId()).eq(CaseWorkRecord::getDeleteFlag, 0)
                .eq(CaseWorkRecord::getCreatorUserId, context.getUserId());
    }

    /** 一次查询案件全部关联，按用途和归属过滤后供所有记录复用，避免逐记录查询附件。 */
    private Map<String, FileUploadVO> materials(CaseRecord row) {
        return files.listFilesByBiz(CaseRules.BIZ_TYPE, row.getId()).stream()
                .filter(file -> CaseRules.BIZ_TYPE.equals(file.getBizType()) && row.getId().equals(file.getBizId())
                        && CaseWorkRecordRules.FILE_PURPOSE.equals(file.getBizPurpose()) && StringUtils.hasText(file.getRelationId()))
                .collect(Collectors.toMap(FileUploadVO::getRelationId, file -> file, (left, right) -> left, LinkedHashMap::new));
    }

    /** 只能保留当前记录原有材料，不能抢占其他记录或外部传入的关联。 */
    private Set<String> validateRetained(CaseWorkRecord row, List<String> requested) {
        List<String> ids = requested == null ? List.of() : requested;
        Set<String> retained = new LinkedHashSet<>(ids);
        if (retained.size() != ids.size() || retained.stream().anyMatch(id -> !StringUtils.hasText(id) || id.length() > 64)
                || !new LinkedHashSet<>(relationIds(row)).containsAll(retained))
            throw new IllegalArgumentException("保留材料不属于当前办案记录");
        return retained;
    }

    /** 原有材料必须仍有当前案件的有效附件关系；已失效材料应由用户移除。 */
    private void requireActiveMaterials(Set<String> retained, Map<String, FileUploadVO> materialMap) {
        if (!materialMap.keySet().containsAll(retained)) throw new IllegalArgumentException("部分材料已失效，请刷新后重试");
    }

    private List<String> relationIds(CaseWorkRecord row) {
        return StringUtils.hasText(row.getFileRelationIds()) ? JSON.parseArray(row.getFileRelationIds(), String.class) : List.of();
    }

    /** 操作日志仅保留记录标识、日期及版本，不复制办案正文或文件下载地址。 */
    private String snapshot(CaseWorkRecord row) {
        return JSON.toJSONString(Map.of("recordId", row.getId(), "workDate", row.getWorkDate(), "revision", row.getRevision()));
    }

    /** 与记录写入共用事务；办案日志沿用案件历史入口，不推进案件协同版本。 */
    private void audit(CaseWorkRecord row, String operation, String before, String after, RequestContext context) {
        var entry = new CaseChangeRecord();
        entry.setId(IdWorker.getIdStr());
        entry.setTenantId(context.getTenantId());
        entry.setCaseId(row.getCaseId());
        entry.setOperationType(operation);
        entry.setBeforeSnapshotJson(before);
        entry.setAfterSnapshotJson(after);
        entry.setOperatorUserId(context.getUserId());
        entry.setOperatorName(operators.operatorName(context));
        entry.setOperateTime(java.time.LocalDateTime.now());
        EntityFillUtils.fillAuditFields(entry, context, true);
        if (!changes.save(entry)) throw new IllegalStateException("办案记录操作日志保存失败");
    }

    private CaseWorkRecordVO toVO(CaseWorkRecord row, Map<String, FileUploadVO> materialMap,
                                  boolean canMaintain, RequestContext context) {
        var result = new CaseWorkRecordVO();
        BeanUtils.copyProperties(row, result);
        result.setMaterials(relationIds(row).stream().map(materialMap::get).filter(Objects::nonNull).toList());
        boolean owner = canMaintain && Objects.equals(context.getUserId(), row.getCreatorUserId());
        result.setCanEdit(owner);
        result.setCanDelete(owner);
        return result;
    }

    /** 非HTTP调用同样校验必填和长度，不能绕过请求注解。 */
    private void validateRequest(CaseWorkRecordRequest.Save request) {
        if (request == null || !StringUtils.hasText(request.caseId()) || request.caseId().length() > 64
                || request.workDate() == null || !StringUtils.hasText(request.content())
                || request.content().trim().length() > CaseWorkRecordRules.CONTENT_MAX_LENGTH
                || (request.id() != null && request.id().length() > 64)
                || (request.revision() != null && request.revision() < 0))
            throw new IllegalArgumentException("工作日期、工作内容必填，工作内容最多5000字");
    }

    /** 记录材料限制为常用文档和图片，校验后缀、MIME及10MB上限后复用系统文件校验。 */
    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0 || file.getSize() > CaseWorkRecordRules.MAX_FILE_SIZE)
            throw new IllegalArgumentException("办案材料不能为空且每个不能超过10MB");
        metadata.validateUploadFile(file);
        String extension = metadata.resolveExtension(metadata.resolveFileName(file));
        Set<String> allowed = CaseWorkRecordRules.FILE_MIME_TYPES.get(extension);
        if (allowed == null) throw new IllegalArgumentException("办案材料仅支持pdf、word、excel、png、jpg格式");
        String mime = StringUtils.hasText(file.getContentType())
                ? file.getContentType().split(";", 2)[0].trim().toLowerCase(Locale.ROOT) : "";
        if (!mime.isEmpty() && !"application/octet-stream".equals(mime) && !allowed.contains(mime))
            throw new IllegalArgumentException("办案材料类型与文件后缀不一致");
    }
}
