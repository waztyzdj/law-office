package com.lawoffice.casefile.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;

public interface CaseNumberSequenceMapper {

    @Insert("""
            INSERT INTO case_number_sequence
                (id, tenant_id, case_type, case_date, `last_value`, create_time, update_time)
            VALUES (#{id}, #{tenantId}, #{caseType}, #{caseDate}, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            ON DUPLICATE KEY UPDATE `last_value` = `last_value` + 1, update_time = CURRENT_TIMESTAMP
            """)
    int advance(@Param("id") String id, @Param("tenantId") String tenantId,
                @Param("caseType") String caseType, @Param("caseDate") LocalDate caseDate);

    @Select("""
            SELECT `last_value` FROM case_number_sequence
            WHERE tenant_id = #{tenantId} AND case_type = #{caseType} AND case_date = #{caseDate}
            FOR UPDATE
            """)
    int readAllocatedValue(@Param("tenantId") String tenantId, @Param("caseType") String caseType,
                           @Param("caseDate") LocalDate caseDate);

    @Insert("""
            INSERT INTO case_serial_sequence (id,tenant_id,serial_month,`last_value`,create_time,update_time)
            VALUES (#{id},#{tenantId},#{month},1,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
            ON DUPLICATE KEY UPDATE `last_value`=`last_value`+1,update_time=CURRENT_TIMESTAMP
            """)
    int advanceSerial(@Param("id") String id,@Param("tenantId") String tenantId,@Param("month") LocalDate month);

    @Select("""
            SELECT `last_value` FROM case_serial_sequence
            WHERE tenant_id=#{tenantId} AND serial_month=#{month} FOR UPDATE
            """)
    int readSerial(@Param("tenantId") String tenantId,@Param("month") LocalDate month);

    @Insert("""
            INSERT INTO case_file_number_sequence (id,tenant_id,case_id,file_prefix,`last_value`,create_time,update_time)
            VALUES (#{id},#{tenantId},#{caseId},#{prefix},1,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
            ON DUPLICATE KEY UPDATE `last_value`=`last_value`+1,update_time=CURRENT_TIMESTAMP
            """)
    int advanceFile(@Param("id") String id,@Param("tenantId") String tenantId,
                    @Param("caseId") String caseId,@Param("prefix") String prefix);

    @Select("""
            SELECT `last_value` FROM case_file_number_sequence
            WHERE tenant_id=#{tenantId} AND case_id=#{caseId} AND file_prefix=#{prefix} FOR UPDATE
            """)
    int readFile(@Param("tenantId") String tenantId,@Param("caseId") String caseId,@Param("prefix") String prefix);

    @Update("""
            UPDATE sys_file_relation SET file_no=#{fileNo}
            WHERE id=#{relationId} AND file_id=#{fileId} AND tenant_id=#{tenantId}
              AND biz_type='case' AND biz_id=#{caseId} AND relation_type=1 AND delete_flag=0 AND file_no IS NULL
            """)
    int assignFileNumber(@Param("tenantId") String tenantId,@Param("caseId") String caseId,
                         @Param("relationId") String relationId,@Param("fileId") String fileId,@Param("fileNo") String fileNo);
}
