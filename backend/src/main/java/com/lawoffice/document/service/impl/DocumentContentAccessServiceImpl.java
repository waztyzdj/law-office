package com.lawoffice.document.service.impl;

import static com.lawoffice.document.constant.DocumentCenterConstants.BUSINESS_VIEW_STORE_TYPE;
import static com.lawoffice.system.constant.SysFileConstants.FLAG_YES;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lawoffice.document.dto.DocumentAccessContext;
import com.lawoffice.system.entity.SysFiles;
import com.lawoffice.system.mapper.SysFilesMapper;
import com.lawoffice.document.service.IBusinessFileContentPolicy;
import com.lawoffice.document.service.IDocumentBusinessAccessService;
import com.lawoffice.document.service.IDocumentContentAccessService;
import com.lawoffice.document.service.IDocumentFileAccessService;
import com.lawoffice.document.service.IDocumentFileViewService;
import com.lawoffice.system.service.ISysFileMetadataService;
import com.lawoffice.document.vo.DocumentFileVO;
import com.lawoffice.util.MinioUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class DocumentContentAccessServiceImpl implements IDocumentContentAccessService {

    private final SysFilesMapper sysFilesMapper;
    private final IDocumentBusinessAccessService documentBusinessAccessService;
    private final IDocumentFileAccessService documentFileAccessService;
    private final IDocumentFileViewService documentFileViewService;
    private final ISysFileMetadataService fileMetadataService;
    private final MinioUtils minioUtils;
    private final List<IBusinessFileContentPolicy> contentPolicies;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DocumentFileVO checkDocumentDownload(String fileId, DocumentAccessContext context) {
        SysFiles file = getReadableDocumentFile(fileId, context);
        if (FLAG_YES.equals(file.getIzFolder())) {
            throw new IllegalArgumentException("文件夹不能下载");
        }
        if (!documentFileAccessService.canDownload(file, context)) {
            throw new IllegalArgumentException("无权下载该文件");
        }
        contentPolicies.forEach(policy -> policy.requireContentAccess(fileId, context.toRequestContext()));
        file.setDownCount((file.getDownCount() == null ? 0 : file.getDownCount()) + 1);
        sysFilesMapper.updateById(file);
        return documentFileViewService.buildDocumentVO(file, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DocumentFileVO checkDocumentPreview(String fileId, DocumentAccessContext context) {
        SysFiles file = checkDocumentReadAccess(fileId, context);
        file.setReadCount((file.getReadCount() == null ? 0 : file.getReadCount()) + 1);
        sysFilesMapper.updateById(file);
        return documentFileViewService.buildDocumentVO(file, context);
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentFileVO checkDocumentRead(String fileId, DocumentAccessContext context) {
        SysFiles file = checkDocumentReadAccess(fileId, context);
        return documentFileViewService.buildDocumentVO(file, context);
    }

    @Override
    @Transactional(readOnly = true)
    public InputStream openDocumentContent(String fileId, DocumentAccessContext context) {
        SysFiles file = checkDocumentReadAccess(fileId, context);
        if (!StringUtils.hasText(file.getUrl())) {
            throw new IllegalArgumentException("文档内容不存在，无法读取");
        }
        return minioUtils.downloadFile(file.getUrl());
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentFileVO checkDocumentEdit(String fileId, DocumentAccessContext context) {
        SysFiles file = checkDocumentReadAccess(fileId, context);
        if (Objects.equals(file.getDeleteFlag(), 1)) {
            throw new IllegalArgumentException("回收站中的文档不允许编辑");
        }
        assertNotBusinessReadonlyDocument(file);
        if (!documentFileAccessService.canUpdate(file, context)) {
            throw new IllegalArgumentException("无权编辑该文档");
        }
        return documentFileViewService.buildDocumentVO(file, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveDocumentEdit(
            String fileId,
            DocumentAccessContext context,
            InputStream inputStream,
            String contentType,
            Long contentLength,
            boolean touchUpdateTime) {
        SysFiles file = checkDocumentReadAccess(fileId, context);
        if (Objects.equals(file.getDeleteFlag(), 1)) {
            throw new IllegalArgumentException("回收站中的文档不允许编辑");
        }
        assertNotBusinessReadonlyDocument(file);
        if (!documentFileAccessService.canUpdate(file, context)) {
            throw new IllegalArgumentException("无权保存该文档");
        }
        if (!StringUtils.hasText(file.getUrl())) {
            throw new IllegalArgumentException("文档内容不存在，无法保存");
        }
        String safeContentType = fileMetadataService.safeContentType(contentType);
        minioUtils.replaceFile(file.getUrl(), inputStream, safeContentType);
        if (contentLength != null && contentLength > 0) {
            file.setFileSize(contentLength / 1024.0);
        }
        fillUpdate(file, context.username());
        sysFilesMapper.updateById(file);
    }

    /**
     * 读取内容前统一校验文件存在、不是文件夹，并确认当前用户具备查看权限。
     */
    private SysFiles checkDocumentReadAccess(String fileId, DocumentAccessContext context) {
        SysFiles file = getReadableDocumentFile(fileId, context);
        if (FLAG_YES.equals(file.getIzFolder())) {
            throw new IllegalArgumentException("文件夹不能预览");
        }
        documentFileAccessService.assertCanViewDocument(file, context);
        contentPolicies.forEach(policy -> policy.requireContentAccess(fileId, context.toRequestContext()));
        return file;
    }

    /**
     * 回收站文件只允许所有者读取元数据，避免被共享或业务关系继续打开内容。
     */
    private SysFiles getReadableDocumentFile(String fileId, DocumentAccessContext context) {
        SysFiles file = getFileIncludingDeleted(fileId, context.tenantId());
        if (file == null) {
            throw new IllegalArgumentException("文件不存在或已删除");
        }
        if (Objects.equals(file.getDeleteFlag(), 1)) {
            assertOwner(file, context.username());
        }
        return file;
    }

    /**
     * 业务文档在文档中心只承担聚合查看入口，内容维护必须回到对应业务模块处理。
     */
    private void assertNotBusinessReadonlyDocument(SysFiles file) {
        if (file == null) {
            return;
        }
        if (BUSINESS_VIEW_STORE_TYPE.equals(file.getStoreType())
                || documentBusinessAccessService.hasActiveBusinessRelation(file.getId(), file.getTenantId())) {
            throw new IllegalArgumentException("业务文档只允许查看，请在业务模块中维护");
        }
    }

    /**
     * 下载、预览和编辑入口需要识别回收站状态，因此这里读取当前租户下包含已删除的文件。
     */
    private SysFiles getFileIncludingDeleted(String fileId, String tenantId) {
        if (!StringUtils.hasText(fileId)) {
            return null;
        }
        return sysFilesMapper.selectOne(Wrappers.lambdaQuery(SysFiles.class)
                .eq(SysFiles::getId, fileId)
                .eq(SysFiles::getTenantId, tenantId)
                .last("LIMIT 1"));
    }

    /**
     * 回收站访问和编辑类操作必须以文件创建人为所有者口径。
     */
    private void assertOwner(SysFiles file, String username) {
        if (!StringUtils.hasText(username) || file == null || !Objects.equals(file.getCreateBy(), username)) {
            throw new IllegalArgumentException("无权管理该文档");
        }
    }

    private void fillUpdate(SysFiles file, String username) {
        file.setUpdateBy(username);
        file.setUpdateTime(LocalDateTime.now());
    }
}
