package com.lawoffice.home.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lawoffice.home.entity.WorkbenchUserCard;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface WorkbenchUserCardMapper extends BaseMapper<WorkbenchUserCard> {
    /** 在当前租户内按稳定顺序选择有效管理员，优先系统 admin 账号。 */
    @Select("""
            SELECT DISTINCT u.id, u.username FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id = u.id AND ur.delete_flag = 0
            JOIN sys_role r ON r.id = ur.role_id AND r.tenant_id = ur.tenant_id AND r.delete_flag = 0
            WHERE ur.tenant_id = #{tenantId} AND r.role_code = #{roleCode}
              AND u.delete_flag = 0 AND u.status = 1
            ORDER BY CASE WHEN u.username = 'admin' THEN 0 ELSE 1 END, u.username, u.id
            """)
    List<java.util.Map<String, Object>> listLayoutAdministrators(@Param("tenantId") String tenantId,
            @Param("roleCode") String roleCode);

}
