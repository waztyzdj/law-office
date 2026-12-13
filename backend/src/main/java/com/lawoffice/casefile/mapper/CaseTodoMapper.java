package com.lawoffice.casefile.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.vo.CaseTodoVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 阶段、收款、申请审核及本人发票分配确认分别作为待办事实，办理后保留本人记录。 */
@Mapper
public interface CaseTodoMapper {
    String TASKS = """
            FROM (
            <if test="risk">
              SELECT s.id,c.id AS case_id,c.case_no,c.case_title,s.stage_code,NULL AS request_type,NULL AS request_id,
                s.submitter_name,s.stage_status AS status,s.submitted_at,s.reviewed_at
              FROM case_stage_instance s
              JOIN case_record c ON c.id=s.case_id AND c.tenant_id=s.tenant_id AND c.delete_flag=0
              WHERE s.tenant_id=#{tenantId} AND s.delete_flag=0 AND s.stage_code IN ('intake','contract','closing')
                AND s.case_id IN (SELECT id FROM case_record ${ew.customSqlSegment})
              <choose>
                <when test="done">
                  AND s.stage_status IN ('approved','rejected') AND s.reviewer_user_id=#{userId}
                </when>
                <otherwise>
                  AND s.stage_status='pending'
                  AND ((s.stage_code='intake' AND c.case_status='risk_review')
                    OR (s.stage_code='contract' AND c.case_status='contract_pending')
                    OR (s.stage_code='closing' AND c.case_status='close_risk_pending'))
                </otherwise>
              </choose>
              UNION ALL
              SELECT a.id,c.id AS case_id,c.case_no,c.case_title,'contract_application' AS stage_code,
                'contract' AS request_type,a.id AS request_id,
                a.applicant_name AS submitter_name,a.application_status AS status,a.applied_at AS submitted_at,a.reviewed_at
              FROM case_contract_application a
              JOIN case_record c ON c.id=a.case_id AND c.tenant_id=a.tenant_id AND c.delete_flag=0
              WHERE a.tenant_id=#{tenantId} AND a.delete_flag=0
                AND a.case_id IN (SELECT id FROM case_record ${ew.customSqlSegment})
              <choose>
                <when test="done">AND a.application_status IN ('approved','rejected') AND a.reviewer_user_id=#{userId}</when>
                <otherwise>AND a.application_status='pending' AND c.case_status &lt;&gt; 'canceled'</otherwise>
              </choose>
              UNION ALL
              SELECT a.id,c.id AS case_id,c.case_no,c.case_title,'letter_application' AS stage_code,
                'letter' AS request_type,a.id AS request_id,
                a.applicant_name AS submitter_name,a.letter_status AS status,a.applied_at AS submitted_at,a.reviewed_at
              FROM case_letter a
              JOIN case_record c ON c.id=a.case_id AND c.tenant_id=a.tenant_id AND c.delete_flag=0
              WHERE a.tenant_id=#{tenantId} AND a.delete_flag=0
                AND a.case_id IN (SELECT id FROM case_record ${ew.customSqlSegment})
              <choose>
                <when test="done">AND a.letter_status IN ('approved','rejected') AND a.reviewer_user_id=#{userId}</when>
                <otherwise>AND a.letter_status='pending' AND c.case_status &lt;&gt; 'canceled'</otherwise>
              </choose>
            </if>
            <if test="risk and finance">UNION ALL</if>
            <if test="finance">
              SELECT t.id,c.id AS case_id,c.case_no,c.case_title,'receipt' AS stage_code,t.transaction_type AS request_type,NULL AS request_id,
                t.applicant_name AS submitter_name,t.approval_status AS status,
                t.create_time AS submitted_at,t.reviewed_at
              FROM case_finance_transaction t
              JOIN case_record c ON c.id=t.case_id AND c.tenant_id=t.tenant_id AND c.delete_flag=0
              WHERE t.tenant_id=#{tenantId} AND t.delete_flag=0
                AND t.transaction_type IN ('receipt','refund','invoice_void','invoice_refund')
                AND t.case_id IN (SELECT id FROM case_record ${ew.customSqlSegment})
              <choose>
                <when test="done">
                  AND t.approval_status IN ('approved','rejected') AND t.reviewer_user_id=#{userId}
                </when>
                <otherwise>
                  AND t.approval_status='pending'
                  AND c.case_status &lt;&gt; 'canceled'
                </otherwise>
              </choose>
              UNION ALL
              SELECT a.id,c.id AS case_id,c.case_no,c.case_title,'invoice_application' AS stage_code,
                'invoice' AS request_type,a.id AS request_id,
                a.applicant_name AS submitter_name,a.invoice_status AS status,a.applied_at AS submitted_at,a.reviewed_at
              FROM case_invoice a
              JOIN case_record c ON c.id=a.case_id AND c.tenant_id=a.tenant_id AND c.delete_flag=0
              WHERE a.tenant_id=#{tenantId} AND a.delete_flag=0
                AND a.case_id IN (SELECT id FROM case_record ${ew.customSqlSegment})
              <choose>
                <when test="done">AND a.invoice_status IN ('approved','issued','rejected') AND a.reviewer_user_id=#{userId}</when>
                <otherwise>
                  AND a.invoice_status='pending' AND c.case_status &lt;&gt; 'canceled'
                  AND EXISTS (SELECT 1 FROM case_invoice_allocation allocation
                    WHERE allocation.tenant_id=a.tenant_id AND allocation.case_id=a.case_id
                      AND allocation.invoice_id=a.id AND allocation.delete_flag=0)
                  AND NOT EXISTS (SELECT 1 FROM case_invoice_allocation allocation
                    WHERE allocation.tenant_id=a.tenant_id AND allocation.case_id=a.case_id
                      AND allocation.invoice_id=a.id AND allocation.delete_flag=0
                      AND allocation.subject_type&lt;&gt;'lead_lawyer' AND allocation.consent_status&lt;&gt;'agreed')
                </otherwise>
              </choose>
            </if>
            <if test="(risk or finance) and allocation">UNION ALL</if>
            <if test="allocation">
              SELECT a.id,c.id AS case_id,c.case_no,c.case_title,'invoice_allocation' AS stage_code,
                'invoice' AS request_type,i.id AS request_id,
                i.applicant_name AS submitter_name,a.consent_status AS status,a.create_time AS submitted_at,a.consent_at AS reviewed_at
              FROM case_invoice_allocation a
              JOIN case_invoice i ON i.id=a.invoice_id AND i.tenant_id=a.tenant_id
                AND i.case_id=a.case_id AND i.delete_flag=0
              JOIN case_record c ON c.id=a.case_id AND c.tenant_id=a.tenant_id AND c.delete_flag=0
              WHERE a.tenant_id=#{tenantId} AND a.delete_flag=0 AND a.subject_id=#{userId}
                AND a.case_id IN (SELECT id FROM case_record ${ew.customSqlSegment})
              <choose>
                <when test="done">AND a.consent_status IN ('agreed','rejected')</when>
                <otherwise>AND a.subject_type&lt;&gt;'lead_lawyer' AND a.consent_status='pending' AND i.invoice_status='pending' AND c.case_status &lt;&gt; 'canceled'</otherwise>
              </choose>
              <if test="done">
                UNION ALL
                SELECT b.id,c.id AS case_id,c.case_no,c.case_title,'invoice_allocation' AS stage_code,
                  'invoice' AS request_type,i.id AS request_id,
                  i.applicant_name AS submitter_name,b.action_status AS status,a.create_time AS submitted_at,b.operated_at AS reviewed_at
                FROM case_business_action b
                JOIN case_invoice_allocation a ON a.id=b.related_id AND a.tenant_id=b.tenant_id
                  AND a.case_id=b.case_id AND a.delete_flag=1
                JOIN case_invoice i ON i.id=a.invoice_id AND i.tenant_id=a.tenant_id
                  AND i.case_id=a.case_id AND i.delete_flag=0
                JOIN case_record c ON c.id=b.case_id AND c.tenant_id=b.tenant_id AND c.delete_flag=0
                WHERE b.tenant_id=#{tenantId} AND b.delete_flag=0 AND b.operator_user_id=#{userId}
                  AND b.related_type='invoice_allocation'
                  AND b.action_code IN ('invoice_allocation_agreed','invoice_allocation_rejected')
                  AND b.case_id IN (SELECT id FROM case_record ${ew.customSqlSegment})
              </if>
              <if test="!done">
                UNION ALL
                SELECT i.id,c.id AS case_id,c.case_no,c.case_title,'invoice_allocation_adjustment' AS stage_code,
                  'invoice' AS request_type,i.id AS request_id,
                  i.applicant_name AS submitter_name,'pending' AS status,i.update_time AS submitted_at,NULL AS reviewed_at
                FROM case_invoice i
                JOIN case_record c ON c.id=i.case_id AND c.tenant_id=i.tenant_id AND c.delete_flag=0
                WHERE i.tenant_id=#{tenantId} AND i.delete_flag=0 AND i.invoice_status='rejected'
                  AND c.case_status IN ('contract_approved','contract_effective','contract_terminated','closing','close_rejected')
                  AND i.case_id IN (SELECT id FROM case_record ${ew.customSqlSegment})
                  AND EXISTS (SELECT 1 FROM case_user_relation r
                    WHERE r.tenant_id=i.tenant_id AND r.case_id=i.case_id AND r.user_id=#{userId}
                      AND r.relation_type='lead_lawyer' AND r.delete_flag=0)
                  AND EXISTS (SELECT 1 FROM case_invoice_allocation a
                    WHERE a.tenant_id=i.tenant_id AND a.case_id=i.case_id AND a.invoice_id=i.id
                      AND a.delete_flag=0 AND a.consent_status='rejected')
              </if>
            </if>
            ) case_tasks
            """;

    @Select("""
            <script>
            SELECT id,case_id,case_no,case_title,stage_code,request_type,request_id,submitter_name,status,submitted_at,reviewed_at
            """ + TASKS + """
            ${taskFilter.customSqlSegment}
            <choose>
              <when test="done">ORDER BY reviewed_at DESC,id DESC</when>
              <otherwise>ORDER BY submitted_at DESC,id DESC</otherwise>
            </choose>
            </script>
            """)
    IPage<CaseTodoVO> pageTasks(Page<CaseTodoVO> page,
                              @Param(Constants.WRAPPER) Wrapper<CaseRecord> visible,
                              @Param("tenantId") String tenantId,
                              @Param("userId") String userId,
                              @Param("done") boolean done,
                              @Param("taskFilter") Wrapper<CaseTodoVO> taskFilter,
                    @Param("risk") boolean risk,
                    @Param("finance") boolean finance,
                    @Param("allocation") boolean allocation);

    @Select("<script>SELECT COUNT(*) " + TASKS + "</script>")
    long countTasks(@Param(Constants.WRAPPER) Wrapper<CaseRecord> visible,
                    @Param("tenantId") String tenantId,
                    @Param("userId") String userId,
                    @Param("done") boolean done,
                    @Param("risk") boolean risk,
                    @Param("finance") boolean finance,
                    @Param("allocation") boolean allocation);
}
