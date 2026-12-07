package com.lawoffice.casefile;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseChangeRecord;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.entity.CaseUserRelation;
import com.lawoffice.casefile.entity.CaseWorkRecord;
import com.lawoffice.casefile.mapper.CaseUserRelationMapper;
import com.lawoffice.casefile.mapper.CaseWorkRecordMapper;
import com.lawoffice.casefile.req.CaseWorkRecordRequest;
import com.lawoffice.casefile.service.*;
import com.lawoffice.casefile.service.impl.CaseWorkRecordServiceImpl;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.exception.PermissionDeniedException;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.entity.SysFiles;
import com.lawoffice.system.entity.SysFileRelation;
import com.lawoffice.system.mapper.SysFilesMapper;
import com.lawoffice.system.mapper.SysFileRelationMapper;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.service.impl.SysFileMetadataServiceImpl;
import com.lawoffice.system.service.impl.SysFilesServiceImpl;
import com.lawoffice.system.vo.FileUploadVO;
import com.lawoffice.util.MinioUtils;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.util.List;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CaseWorkRecordServiceTest {
    private final CaseWorkRecordMapper records = mock(CaseWorkRecordMapper.class);
    private final CaseUserRelationMapper members = mock(CaseUserRelationMapper.class);
    private final ICaseAccessService access = mock(ICaseAccessService.class);
    private final IUserService users = mock(IUserService.class);
    private final ICaseReviewAccessService operators = mock(ICaseReviewAccessService.class);
    private final ISysFilesService files = mock(ISysFilesService.class);
    private final ICaseNumberService numbers = mock(ICaseNumberService.class);
    private final ICaseChangeRecordService changes = mock(ICaseChangeRecordService.class);
    private final CaseWorkRecordServiceImpl service = new CaseWorkRecordServiceImpl(records, members, access,
            users, operators, files, new SysFileMetadataServiceImpl(), numbers, changes);
    private final RequestContext context = RequestContext.builder()
            .tenantId("tenant-a").userId("lawyer-a").username("account-a").build();
    private final CaseRecord caseRow = new CaseRecord();
    private final LocalDate date = LocalDate.of(2026, 12, 5);

    @BeforeEach
    void setUp() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "work-record-test");
        TableInfoHelper.initTableInfo(assistant, CaseWorkRecord.class);
        TableInfoHelper.initTableInfo(assistant, CaseUserRelation.class);
        caseRow.setId("case-a"); caseRow.setTenantId("tenant-a"); caseRow.setCaseStatus(CaseRules.DRAFT);
        caseRow.setCreateBy("account-a"); caseRow.setRevision(8L);
        when(access.require(eq("case-a"), eq(context), anyBoolean(), isNull())).thenReturn(caseRow);
        var edit = new Permission(); edit.setPerms(CaseRules.EDIT);
        when(users.getUserPermissionsInCurrentTenant("lawyer-a")).thenReturn(List.of(edit));
        when(members.selectCount(any())).thenReturn(1L);
        when(operators.operatorName(context)).thenReturn("办理律师甲");
        when(files.listFilesByBiz("case", "case-a")).thenReturn(List.of());
        when(records.update(any(CaseWorkRecord.class), any())).thenReturn(1);
        when(changes.save(any(CaseChangeRecord.class))).thenReturn(true);
    }

    @Test
    void shouldCreateRecordWithServerOwnedIdentityAndIndependentRevision() {
        var saved = service.saveRecord(save(null, null, List.of()), List.of(), context);
        assertEquals("lawyer-a", saved.getCreatorUserId());
        assertEquals("办理律师甲", saved.getCreatorName());
        assertEquals("整理证据", saved.getContent());
        assertEquals(0L, saved.getRevision());
        assertTrue(saved.isCanEdit()); assertTrue(saved.isCanDelete());
        assertEquals(8L, caseRow.getRevision());
        verify(records).insert(argThat(row -> "tenant-a".equals(row.getTenantId()) && "[]".equals(row.getFileRelationIds())));
        verify(changes).save(argThat((CaseChangeRecord entry) -> "work_record_create".equals(entry.getOperationType())
                && "lawyer-a".equals(entry.getOperatorUserId()) && !entry.getAfterSnapshotJson().contains("整理证据")));
    }

    @Test
    void shouldRejectDraftCreatorOrAdministratorWithoutCurrentHandlerMembership() {
        when(members.selectCount(any())).thenReturn(0L);
        when(users.isCurrentTenantAdministrator("lawyer-a")).thenReturn(true);
        assertThrows(PermissionDeniedException.class, () -> service.saveRecord(save(null, null, List.of()), List.of(), context));
        verifyNoInteractions(files, numbers, changes);
        verify(records, never()).insert(any(CaseWorkRecord.class));
    }

    @Test
    void shouldRejectCurrentHandlerWithoutEditPermission() {
        when(users.getUserPermissionsInCurrentTenant("lawyer-a")).thenReturn(List.of());
        assertThrows(PermissionDeniedException.class, () -> service.saveRecord(save(null, null, List.of()), List.of(), context));
        verifyNoInteractions(files, numbers, changes);
    }

    @Test
    void shouldRejectNonCreatorEvenWhenAdministratorAndHandler() {
        var other = record(); other.setCreatorUserId("lawyer-other");
        when(records.selectOne(any())).thenReturn(other);
        when(users.isCurrentTenantAdministrator("lawyer-a")).thenReturn(true);
        assertThrows(PermissionDeniedException.class, () -> service.saveRecord(save("record-a", 2L, List.of()), List.of(), context));
        assertThrows(PermissionDeniedException.class, () -> service.deleteRecord(new CaseWorkRecordRequest.Delete("record-a", 2L), context));
        verify(records, never()).update(any(CaseWorkRecord.class), any());
        verifyNoInteractions(files, changes);
    }

    @Test
    void shouldRejectFormerHandlerEditingOwnHistoricalRecord() {
        when(records.selectOne(any())).thenReturn(record());
        when(members.selectCount(any())).thenReturn(0L);
        assertThrows(PermissionDeniedException.class, () -> service.saveRecord(save("record-a", 2L, List.of()), List.of(), context));
        assertThrows(PermissionDeniedException.class, () -> service.deleteRecord(new CaseWorkRecordRequest.Delete("record-a", 2L), context));
    }

    @Test
    void shouldRejectInaccessibleCaseBeforeUploadingOrReturningRecords() {
        when(access.require(eq("case-a"), eq(context), anyBoolean(), isNull())).thenThrow(new IllegalArgumentException("无权访问"));
        assertThrows(IllegalArgumentException.class, () -> service.listForCase("case-a", context));
        assertThrows(IllegalArgumentException.class, () -> service.saveRecord(save(null, null, List.of()), List.of(), context));
        verifyNoInteractions(records, files, numbers);
    }

    @Test
    void shouldRejectStaleRevisionAndDifferentCaseBeforeFileChanges() {
        when(records.selectOne(any())).thenReturn(record());
        assertThrows(IllegalArgumentException.class, () -> service.saveRecord(save("record-a", 1L, List.of()), List.of(), context));
        assertThrows(IllegalArgumentException.class, () -> service.deleteRecord(new CaseWorkRecordRequest.Delete("record-a", 1L), context));
        var otherCase = record(); otherCase.setCaseId("case-other");
        when(records.selectOne(any())).thenReturn(otherCase);
        assertThrows(IllegalArgumentException.class, () -> service.saveRecord(save("record-a", 2L, List.of()), List.of(), context));
        verifyNoInteractions(files, numbers, changes);
    }

    @Test
    void shouldRejectRetainingAnotherRecordsMaterialOrNewRecordMaterial() {
        when(records.selectOne(any())).thenReturn(record());
        assertThrows(IllegalArgumentException.class, () -> service.saveRecord(save("record-a", 2L, List.of("foreign-relation")), List.of(), context));
        assertThrows(IllegalArgumentException.class, () -> service.saveRecord(save(null, null, List.of("foreign-relation")), List.of(), context));
        verifyNoInteractions(files, numbers, changes);
    }

    @Test
    void shouldRejectInactiveOrOtherCaseMaterialEvenWhenRelationIdWasPreviouslyStored() {
        var existing = record(); existing.setFileRelationIds("[\"relation-a\"]");
        when(records.selectOne(any())).thenReturn(existing);
        var foreign = material("relation-a"); foreign.setBizId("case-other");
        when(files.listFilesByBiz("case", "case-a")).thenReturn(List.of(foreign));
        assertThrows(IllegalArgumentException.class, () -> service.saveRecord(save("record-a", 2L, List.of("relation-a")), List.of(), context));
        verify(files, never()).unbindFile(anyString(), anyString());
        verifyNoInteractions(numbers, changes);
    }

    @Test
    void shouldRetainOnlySelectedMaterialsAndUnbindRemovedRelations() {
        var existing = record(); existing.setFileRelationIds("[\"relation-a\",\"relation-b\"]");
        when(records.selectOne(any())).thenReturn(existing);
        when(files.listFilesByBiz("case", "case-a")).thenReturn(List.of(material("relation-a"), material("relation-b")));
        var saved = service.saveRecord(save("record-a", 2L, List.of("relation-a")), List.of(), context);
        assertEquals(3L, saved.getRevision());
        assertEquals(List.of("relation-a"), saved.getMaterials().stream().map(FileUploadVO::getRelationId).toList());
        verify(files).unbindFile("account-a", "relation-b");
        verify(files, never()).unbindFile("account-a", "relation-a");
    }

    @ParameterizedTest
    @CsvSource({"pdf,application/pdf", "doc,application/msword", "docx,application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "xls,application/vnd.ms-excel", "xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "png,image/png", "jpg,image/jpeg", "jpeg,image/jpeg"})
    void shouldUploadSupportedMaterialsWithCaseBindingAndFjNumber(String extension, String mime) {
        var file = new MockMultipartFile("files", "办案材料." + extension, mime, new byte[]{1, 2, 3});
        FileUploadVO uploaded = material("relation-new");
        when(files.uploadFile(eq("account-a"), eq(file), any())).thenReturn(uploaded);
        when(numbers.allocateFileNumber(caseRow, "work_record")).thenReturn("FJN2612001001");
        var saved = service.saveRecord(save(null, null, List.of()), List.of(file), context);
        assertEquals(1, saved.getMaterials().size());
        verify(files).uploadFile(eq("account-a"), eq(file), argThat(req -> "case".equals(req.getBizType())
                && "case-a".equals(req.getBizId()) && "work_record".equals(req.getBizPurpose())));
        verify(numbers).assignFileNumber(caseRow, uploaded, "FJN2612001001");
    }

    @Test
    void shouldRejectEmptyOversizedUnsupportedAndMismatchedMimeBeforeUploading() {
        List<MockMultipartFile> invalid = List.of(new MockMultipartFile("files", new byte[0]),
                new MockMultipartFile("files", "big.pdf", "application/pdf", new byte[10 * 1024 * 1024 + 1]),
                new MockMultipartFile("files", "bad.txt", "text/plain", new byte[]{1}),
                new MockMultipartFile("files", "bad.png", "text/html", new byte[]{1}));
        for (var file : invalid) assertThrows(IllegalArgumentException.class,
                () -> service.saveRecord(save(null, null, List.of()), List.of(file), context));
        verifyNoInteractions(files, numbers, changes);
    }

    @Test
    void shouldRequireDateAndNonBlankContentAndEnforceLength() {
        assertThrows(IllegalArgumentException.class, () -> service.saveRecord(new CaseWorkRecordRequest.Save(null, "case-a", null, "内容", null, List.of()), List.of(), context));
        assertThrows(IllegalArgumentException.class, () -> service.saveRecord(new CaseWorkRecordRequest.Save(null, "case-a", date, " \n ", null, List.of()), List.of(), context));
        assertThrows(IllegalArgumentException.class, () -> service.saveRecord(new CaseWorkRecordRequest.Save(null, "case-a", date, "字".repeat(5001), null, List.of()), List.of(), context));
        verifyNoInteractions(access, records, files);
    }

    @Test
    void shouldSoftDeleteOwnerRecordAndUnbindItsMaterialsWithoutDeletingFiles() {
        var existing = record(); existing.setFileRelationIds("[\"relation-a\"]");
        when(records.selectOne(any())).thenReturn(existing);
        when(files.listFilesByBiz("case", "case-a")).thenReturn(List.of(material("relation-a")));
        service.deleteRecord(new CaseWorkRecordRequest.Delete("record-a", 2L), context);
        verify(records).update(argThat(row -> row.getDeleteFlag() == 1 && row.getRevision() == 3L
                && "account-a".equals(row.getDeleteBy())), any());
        verify(files).unbindFile("account-a", "relation-a");
        verify(changes).save(argThat((CaseChangeRecord entry) -> "work_record_delete".equals(entry.getOperationType())));
        assertEquals(8L, caseRow.getRevision());
    }

    @Test
    void shouldBatchLoadMaterialsAndExposeOwnerControlsOnlyToCurrentHandler() {
        var owner = record(); owner.setFileRelationIds("[\"relation-a\"]");
        var other = record(); other.setId("record-b"); other.setCreatorUserId("lawyer-b");
        when(records.selectList(any())).thenReturn(List.of(owner, other));
        when(files.listFilesByBiz("case", "case-a")).thenReturn(List.of(material("relation-a")));
        var detail = service.listForCase("case-a", context);
        assertTrue(detail.isCanAdd()); assertTrue(detail.getRecords().get(0).isCanEdit());
        assertFalse(detail.getRecords().get(1).isCanEdit());
        assertEquals(1, detail.getRecords().get(0).getMaterials().size());
        verify(files, times(1)).listFilesByBiz("case", "case-a");
        when(members.selectCount(any())).thenReturn(0L);
        detail = service.listForCase("case-a", context);
        assertFalse(detail.isCanAdd()); assertFalse(detail.getRecords().get(0).isCanDelete());
    }

    @Test
    void shouldCleanUploadedMaterialWhenRecordAuditFailsAndOuterTransactionRollsBack() {
        var tableMetadata = new MapperBuilderAssistant(new MybatisConfiguration(), "work-record-upload-rollback");
        TableInfoHelper.initTableInfo(tableMetadata, SysFiles.class);
        TableInfoHelper.initTableInfo(tableMetadata, SysFileRelation.class);
        var fileRows = mock(SysFilesMapper.class);
        var fileRelations = mock(SysFileRelationMapper.class);
        var storage = mock(MinioUtils.class);
        var fileService = new SysFilesServiceImpl(fileRelations, new SysFileMetadataServiceImpl(), storage, null);
        ReflectionTestUtils.setField(fileService, "baseMapper", fileRows);
        var metadata = new HashMap<String, SysFiles>();
        when(fileRows.insert(any(SysFiles.class))).thenAnswer(invocation -> {
            SysFiles row = invocation.getArgument(0); metadata.put(row.getId(), row); return 1;
        });
        when(fileRows.selectById(anyString())).thenAnswer(invocation -> metadata.get(invocation.getArgument(0)));
        when(fileRelations.selectList(any())).thenReturn(List.of());
        var upload = new MockMultipartFile("files", "证据.pdf", "application/pdf", new byte[]{1, 2, 3});
        when(storage.uploadFileAndReturnObjectName(upload)).thenReturn("new-case-material");
        when(changes.save(any(CaseChangeRecord.class))).thenThrow(new IllegalStateException("audit failed"));
        var actualFileService = new CaseWorkRecordServiceImpl(records, members, access, users, operators,
                fileService, new SysFileMetadataServiceImpl(), numbers, changes);
        TenantContextHolder.setCurrentTenantId("tenant-a");
        TransactionSynchronizationManager.initSynchronization();
        try {
            var failure = assertThrows(IllegalStateException.class,
                    () -> actualFileService.saveRecord(save(null, null, List.of()), List.of(upload), context));
            assertEquals("audit failed", failure.getMessage());
            verify(records).insert(any(CaseWorkRecord.class));
            verify(storage, never()).deleteFile(anyString());
            var callbacks = TransactionSynchronizationManager.getSynchronizations();
            TransactionSynchronizationManager.clearSynchronization();
            callbacks.forEach(callback -> callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
            verify(storage, times(1)).deleteFile("new-case-material");
            verify(storage, never()).deleteFile("existing-shared-object");
        } finally {
            if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization();
            TenantContextHolder.clear();
        }
    }

    private CaseWorkRecordRequest.Save save(String id, Long revision, List<String> retained) {
        return new CaseWorkRecordRequest.Save(id, "case-a", date, "  整理证据  ", revision, retained);
    }

    private CaseWorkRecord record() {
        var row = new CaseWorkRecord(); row.setId("record-a"); row.setTenantId("tenant-a"); row.setCaseId("case-a");
        row.setCreatorUserId("lawyer-a"); row.setCreatorName("办理律师甲"); row.setRevision(2L);
        row.setWorkDate(date); row.setContent("原记录"); row.setFileRelationIds("[]"); row.setDeleteFlag(0);
        return row;
    }

    private FileUploadVO material(String relationId) {
        var material = new FileUploadVO(); material.setRelationId(relationId); material.setFileId("file-" + relationId);
        material.setBizType("case"); material.setBizId("case-a"); material.setBizPurpose("work_record");
        return material;
    }
}
