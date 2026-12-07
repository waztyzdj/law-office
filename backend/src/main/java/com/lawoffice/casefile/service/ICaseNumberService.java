package com.lawoffice.casefile.service;

import com.lawoffice.casefile.constant.CaseType;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.system.vo.FileUploadVO;

import java.time.LocalDate;

public interface ICaseNumberService {

    /**
     * 在案件创建事务中按当前租户、案件类型和年份分配编号。
     *
     * @param caseType 案件类型
     * @param caseDate 首次保存的业务日期
     * @return 案件类型中文编号、年份和四位起步年度流水组成的案件编号
     */
    String allocate(CaseType caseType, LocalDate caseDate);

    /** 创建事务内按当前租户和上海自然月分配 NYYMMxxx 流水号，跨案件类型共用，超过 999 拒绝。 */
    String allocateSerial(LocalDate caseDate);

    /** 调用方须已锁定案件，在上传前按合同 HT、结案 JA 或其他 FJ 分配本案独立序列，删除/覆盖不复用。 */
    String allocateFileNumber(CaseRecord row,String purpose);

    /** 将预分配编号写入本租户本案新上传的有效附件关系，并同步上传响应；不接受客户端编号。 */
    void assignFileNumber(CaseRecord row,FileUploadVO uploaded,String fileNo);
}
