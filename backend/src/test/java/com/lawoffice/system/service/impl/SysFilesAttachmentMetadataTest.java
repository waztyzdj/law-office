package com.lawoffice.system.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.system.entity.SysFileRelation;
import com.lawoffice.system.entity.SysFiles;
import com.lawoffice.system.mapper.SysFileRelationMapper;
import com.lawoffice.system.mapper.SysFilesMapper;
import com.lawoffice.util.MinioUtils;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SysFilesAttachmentMetadataTest {
    private final SysFileRelationMapper relations=mock(SysFileRelationMapper.class);
    private final SysFilesMapper files=mock(SysFilesMapper.class);
    private final MinioUtils storage=mock(MinioUtils.class);
    private final SysFilesServiceImpl service=new SysFilesServiceImpl(relations,new SysFileMetadataServiceImpl(),storage,null);
    private SysFileRelation relation;

    @BeforeEach
    void setUp() {
        var metadata=new MapperBuilderAssistant(new MybatisConfiguration(),"file-metadata-test");
        TableInfoHelper.initTableInfo(metadata,SysFileRelation.class);TableInfoHelper.initTableInfo(metadata,SysFiles.class);
        ReflectionTestUtils.setField(service,"baseMapper",files);
        TenantContextHolder.setCurrentTenantId("tenant-a");
        relation=new SysFileRelation();relation.setId("relation-a");relation.setFileId("file-a");relation.setBizId("record-a");
        var file=new SysFiles();file.setId("file-a");file.setFileName("附件.pdf");file.setFileSize(1.0);
        when(relations.selectList(any())).thenReturn(List.of(relation));when(files.selectList(any())).thenReturn(List.of(file));
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
        if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void shouldExposeCaseNumberFromTheRelationWithoutReassigningIt() {
        relation.setBizType("case");relation.setFileNo("JAN2612001001");
        var result=service.listFilesByBiz("case","record-a");
        assertEquals("JAN2612001001",result.get(0).getFileNo());assertEquals("relation-a",result.get(0).getRelationId());
        verify(relations,never()).updateById(any(SysFileRelation.class));
    }

    @ParameterizedTest
    @ValueSource(strings={"message","workflow_approval"})
    void shouldKeepOtherModulesFileMetadataValidWithoutCaseNumber(String bizType) {
        relation.setBizType(bizType);
        var result=service.listFilesByBiz(bizType,"record-a");
        assertEquals("附件.pdf",result.get(0).getFileName());assertEquals(bizType,result.get(0).getBizType());
        assertNull(result.get(0).getFileNo());
        verify(relations,never()).updateById(any(SysFileRelation.class));
    }

    @Test
    void shouldKeepUploadedObjectWhenOuterTransactionCommits() {
        TransactionSynchronizationManager.initSynchronization();
        var file=uploadFile();
        when(storage.uploadFileAndReturnObjectName(file)).thenReturn("new-object");

        service.uploadFile("uploader",file,null);
        complete(TransactionSynchronization.STATUS_COMMITTED);

        verify(storage,never()).deleteFile(anyString());
    }

    @Test
    void shouldDeleteOnlyNewUploadedObjectWhenOuterTransactionRollsBack() {
        TransactionSynchronizationManager.initSynchronization();
        var file=uploadFile();
        when(storage.uploadFileAndReturnObjectName(file)).thenReturn("new-object");

        service.uploadFile("uploader",file,null);
        verify(storage,never()).deleteFile(anyString());
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(storage,times(1)).deleteFile("new-object");
        verify(storage,never()).deleteFile("existing-shared-object");
    }

    @Test
    void shouldCleanFirstObjectAfterSecondUploadFailsWithoutDeletingSecondObjectTwice() {
        TransactionSynchronizationManager.initSynchronization();
        var file=uploadFile();
        when(storage.uploadFileAndReturnObjectName(file)).thenReturn("first-object","second-object");
        when(files.insert(any(SysFiles.class))).thenReturn(1).thenThrow(new IllegalStateException("metadata failed"));

        service.uploadFile("uploader",file,null);
        assertThrows(IllegalStateException.class,() -> service.uploadFile("uploader",file,null));
        verify(storage,times(1)).deleteFile("second-object");
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(storage,times(1)).deleteFile("first-object");
        verify(storage,times(1)).deleteFile("second-object");
    }

    @Test
    void shouldKeepOriginalFailureWhenRollbackObjectCleanupFails() {
        TransactionSynchronizationManager.initSynchronization();
        var file=uploadFile();
        when(storage.uploadFileAndReturnObjectName(file)).thenReturn("new-object");
        doThrow(new IllegalStateException("storage unavailable")).when(storage).deleteFile("new-object");

        service.uploadFile("uploader",file,null);

        assertDoesNotThrow(() -> complete(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(storage).deleteFile("new-object");
    }

    private MockMultipartFile uploadFile() {
        return new MockMultipartFile("file","附件.pdf","application/pdf",new byte[]{1,2,3});
    }

    private void complete(int status) {
        var callbacks=TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        callbacks.forEach(callback -> callback.afterCompletion(status));
    }
}
