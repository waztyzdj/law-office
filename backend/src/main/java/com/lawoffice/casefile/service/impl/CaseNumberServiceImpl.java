package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.constant.CaseType;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseNumberSequenceMapper;
import com.lawoffice.casefile.service.ICaseNumberService;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.system.vo.FileUploadVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class CaseNumberServiceImpl implements ICaseNumberService {

    private final CaseNumberSequenceMapper sequenceMapper;

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public String allocate(CaseType caseType, LocalDate caseDate) {
        String tenantId = TenantContextHolder.getCurrentTenantId();
        if (!StringUtils.hasText(tenantId) || caseType == null || caseDate == null) {
            throw new IllegalArgumentException("租户、案件类型和取号日期不能为空");
        }

        LocalDate yearKey = LocalDate.of(caseDate.getYear(), 1, 1);
        // 同一年内统一锁定该序列行，案件删除也不会删除或回退流水。
        sequenceMapper.advance(IdWorker.getIdStr(), tenantId, caseType.code(), yearKey);
        int value = sequenceMapper.readAllocatedValue(tenantId, caseType.code(), yearKey);

        return String.format(Locale.ROOT, "【%d】粤敬德%s字第%04d号",
                caseDate.getYear(), caseType.prefix(), value);
    }
    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public String allocateSerial(LocalDate caseDate) {
        String tenantId=requireTenant();
        if (caseDate==null) throw new IllegalArgumentException("取号日期不能为空");
        LocalDate month=caseDate.withDayOfMonth(1);
        sequenceMapper.advanceSerial(IdWorker.getIdStr(),tenantId,month);
        int value=sequenceMapper.readSerial(tenantId,month);
        requireCapacity(value,"本租户当月案件流水号已达到999个上限");
        return String.format(Locale.ROOT,"N%02d%02d%03d",caseDate.getYear()%100,caseDate.getMonthValue(),value);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public String allocateFileNumber(CaseRecord row,String purpose) {
        String tenantId=requireCaseSerial(row);
        String prefix=CaseRules.CONTRACT_FILE_PURPOSE.equals(purpose) ? CaseRules.CONTRACT_FILE_PREFIX
                : purpose!=null && CaseRules.CLOSURE_FILE_PURPOSES.contains(purpose) ? CaseRules.CLOSURE_FILE_PREFIX
                : CaseRules.OTHER_FILE_PREFIX;
        sequenceMapper.advanceFile(IdWorker.getIdStr(),tenantId,row.getId(),prefix);
        int value=sequenceMapper.readFile(tenantId,row.getId(),prefix);
        requireCapacity(value,"本案"+prefix+"附件编号已达到999个上限");
        return prefix+row.getCaseSerialNo()+String.format(Locale.ROOT,"%03d",value);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void assignFileNumber(CaseRecord row,FileUploadVO uploaded,String fileNo) {
        String tenantId=requireCaseSerial(row);
        if (uploaded==null || !StringUtils.hasText(uploaded.getRelationId()) || !StringUtils.hasText(uploaded.getFileId())
                || fileNo==null || !fileNo.matches("(?:HT|JA|FJ)"+row.getCaseSerialNo()+"[0-9]{3}")
                || fileNo.endsWith("000")) throw new IllegalArgumentException("附件编号或文件关联无效");
        if (sequenceMapper.assignFileNumber(tenantId,row.getId(),uploaded.getRelationId(),uploaded.getFileId(),fileNo)!=1)
            throw new IllegalStateException("附件编号关联保存失败");
        uploaded.setFileNo(fileNo);
    }

    /** 显式检查租户，编号分配不能依赖请求传入的归属。 */
    private String requireTenant() {
        String tenantId=TenantContextHolder.getCurrentTenantId();
        if (!StringUtils.hasText(tenantId)) throw new IllegalArgumentException("缺少有效租户上下文");
        return tenantId;
    }

    /** 历史案件先执行编号回填，不在上传时用主键伪造或重新分配案件流水号。 */
    private String requireCaseSerial(CaseRecord row) {
        String tenantId=requireTenant();
        if (row==null || !tenantId.equals(row.getTenantId()) || !StringUtils.hasText(row.getId()))
            throw new IllegalArgumentException("案件归属无效");
        if (row.getCaseSerialNo()==null || !row.getCaseSerialNo().matches("N[0-9]{2}(?:0[1-9]|1[0-2])[0-9]{3}")
                || row.getCaseSerialNo().endsWith("000")) throw new IllegalArgumentException("案件流水号缺失，请先执行编号升级回填");
        return tenantId;
    }

    /** 三位流水固定宽度，满号时回滚本事务内的递增，不能溢出成四位。 */
    private void requireCapacity(int value,String message) {
        if (value<1 || value>999) throw new IllegalArgumentException(message);
    }
}
