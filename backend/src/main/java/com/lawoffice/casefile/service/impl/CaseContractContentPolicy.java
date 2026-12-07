package com.lawoffice.casefile.service.impl;

import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.document.service.IBusinessFileContentPolicy;
import com.lawoffice.framework.dto.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** 内容读取统一补充申请校验，防止文件所有者、共享授权或文档中心绕过合同获取流程。 */
@Component
@RequiredArgsConstructor
public class CaseContractContentPolicy implements IBusinessFileContentPolicy {
    private final JdbcTemplate jdbc;
    private final ICaseAccessService access;

    @Override
    public void requireContentAccess(String fileId,RequestContext context) {
        var contracts=jdbc.queryForList("""
                SELECT c.id,c.case_id FROM case_contract c
                JOIN sys_file_relation r ON r.id=c.file_relation_id AND r.tenant_id=c.tenant_id AND r.delete_flag=0
                    AND r.biz_type='case' AND r.biz_id=c.case_id
                WHERE c.tenant_id=? AND r.file_id=? AND c.contract_type='formal'
                  AND c.contract_status IN ('approved','effective','terminated') AND c.delete_flag=0
                """,context.getTenantId(),fileId);
        for (var contract:contracts) {
            if (!StringUtils.hasText(context.getUserId())) {
                throw new IllegalArgumentException("请重新打开案件并通过申请合同获取文件");
            }
            var row=access.require((String)contract.get("case_id"),context,false,null);
            if (CaseRules.CANCELED.equals(row.getCaseStatus())) throw new IllegalArgumentException("案件已作废，不能获取合同");
            Integer count=jdbc.queryForObject("""
                    SELECT COUNT(*) FROM case_contract_application
                    WHERE tenant_id=? AND case_id=? AND contract_id=? AND applicant_user_id=?
                      AND application_status='approved' AND delete_flag=0
                    """,Integer.class,context.getTenantId(),row.getId(),contract.get("id"),context.getUserId());
            if (count==null || count==0) throw new IllegalArgumentException("请先提交合同获取申请，风控审核通过后再获取正式合同");
        }
    }
}
