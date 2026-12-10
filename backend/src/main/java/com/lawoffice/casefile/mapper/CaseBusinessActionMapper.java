package com.lawoffice.casefile.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lawoffice.casefile.entity.CaseBusinessAction;
import com.lawoffice.casefile.vo.CaseLifecycleDetailVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface CaseBusinessActionMapper extends BaseMapper<CaseBusinessAction> {
    /** 查询按时间倒序排列的案件日志，仅为本案有效收支关联补充交易类型，兼容未填写关联类型的旧日志。 */
    @Select("""
            SELECT a.action_code, a.action_status, a.stage_code,
                   CASE WHEN NULLIF(TRIM(a.operator_name),'') IS NULL
                              OR a.operator_name IN (a.create_by,u.username)
                        THEN COALESCE(NULLIF(TRIM(u.realname),''),a.operator_name)
                        ELSE a.operator_name END AS operator_name,
                   a.operated_at, a.remark,
                   t.transaction_type
            FROM case_business_action a
            LEFT JOIN sys_user_tenant ut ON ut.user_id=a.operator_user_id AND ut.tenant_id=a.tenant_id
                AND ut.delete_flag=0 AND ut.status='1'
            LEFT JOIN sys_user u ON u.id=ut.user_id AND u.delete_flag=0
            LEFT JOIN case_finance_transaction t
              ON a.action_code = 'receipt_record'
             AND (a.related_type = 'finance_transaction' OR a.related_type IS NULL OR a.related_type = '')
             AND t.id = a.related_id AND t.tenant_id = a.tenant_id AND t.case_id = a.case_id
            WHERE a.tenant_id = #{tenantId} AND a.case_id = #{caseId} AND a.delete_flag = 0
            ORDER BY a.operated_at DESC, a.id DESC
            """)
    List<CaseLifecycleDetailVO.ActionRecord> selectActionRecords(@Param("tenantId") String tenantId,
                                                                 @Param("caseId") String caseId);
}
