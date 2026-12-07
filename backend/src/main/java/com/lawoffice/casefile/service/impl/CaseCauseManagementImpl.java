package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseCause;
import com.lawoffice.casefile.mapper.CaseCauseMapper;
import com.lawoffice.casefile.req.CaseRequest.Cause;
import com.lawoffice.casefile.service.ICaseCauseManagement;
import com.lawoffice.system.entity.Permission;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.framework.exception.PermissionDeniedException;
import com.lawoffice.framework.config.TenantContextHolder;
import com.lawoffice.framework.dto.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import com.lawoffice.util.EntityFillUtils;
import java.util.*;

@Service
@RequiredArgsConstructor
public class CaseCauseManagementImpl implements ICaseCauseManagement {
    private final IUserService users;
    private final CaseCauseMapper mapper;
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public List<Map<String,Object>> list(String category,RequestContext ctx) {
        var query=new QueryWrapper<CaseCause>().eq("tenant_id",tenant(ctx)).eq("delete_flag",0)
                .orderByAsc("level","sort_order","cause_code");
        Set<String> codes = permissionCodes(ctx);
        boolean caseLookup = codes.contains(CaseRules.VIEW) || codes.contains(CaseRules.EDIT);
        Set<String> categories = new HashSet<>();
        if (caseLookup || codes.contains(CaseRules.CAUSE_VIEW) || codes.contains(CaseRules.CAUSE_EDIT)) {
            categories.addAll(CaseRules.CAUSES);
        }
        if (caseLookup || codes.contains(CaseRules.PROJECT_TYPE_VIEW) || codes.contains(CaseRules.PROJECT_TYPE_EDIT)) {
            categories.add(CaseRules.PROJECT);
        }
        if (StringUtils.hasText(category)) {
            if (!categories.contains(category)) throw new PermissionDeniedException("无权查询该分类", viewPermission(category));
            query.eq("cause_category", category);
        } else {
            if (categories.isEmpty()) throw new PermissionDeniedException("没有可查询的分类", CaseRules.CAUSE_VIEW);
            query.in("cause_category", categories);
        }
        return mapper.selectList(query).stream().<Map<String,Object>>map(n->{
            var item=new LinkedHashMap<String,Object>();
            item.put("id",n.getId()); item.put("parentId",n.getParentId()); item.put("causeCode",n.getCauseCode());
            item.put("causeName",n.getCauseName()); item.put("causeCategory",n.getCauseCategory());
            item.put("level",n.getLevel()); item.put("sortOrder",n.getSortOrder()); item.put("status",n.getStatus());
            return item;
        }).toList();
    }

    @Transactional(rollbackFor=Exception.class)
    public Map<String,Object> save(Cause req,RequestContext ctx) {
        String tenant=tenant(ctx);
        if(!CaseRules.CAUSES.contains(req.causeCategory()) && !CaseRules.PROJECT.equals(req.causeCategory()))
            throw new IllegalArgumentException("案由分类不合法");
        requireEdit(req.causeCategory(), ctx);
        if(!Set.of(CaseRules.ENABLED,CaseRules.DISABLED).contains(req.status())) throw new IllegalArgumentException("节点状态不合法");
        CaseCause node=StringUtils.hasText(req.id())
                ? mapper.selectOne(new QueryWrapper<CaseCause>().eq("id",req.id()).eq("tenant_id",tenant).eq("delete_flag",0).last("FOR UPDATE"))
                : new CaseCause();
        if (node == null) throw new IllegalArgumentException("案由节点不存在");
        boolean fresh = node.getId() == null;
        if (!fresh && CaseRules.PROJECT.equals(node.getCauseCategory()) != CaseRules.PROJECT.equals(req.causeCategory())) {
            throw new IllegalArgumentException("案由与项目类型之间不能转换");
        }
        String parent=StringUtils.hasText(req.parentId())?req.parentId():"0";
        int level=1;
        if(!"0".equals(parent)) {
            if(parent.equals(req.id())) throw new IllegalArgumentException("父节点不能为自身");
            CaseCause p=mapper.selectOne(new QueryWrapper<CaseCause>().eq("id",parent).eq("tenant_id",tenant).eq("delete_flag",0).last("FOR UPDATE"));
            if(p==null || !req.causeCategory().equals(p.getCauseCategory())) throw new IllegalArgumentException("父节点不存在或分类不同");
            level=p.getLevel()+1;
            if (level > 100) throw new IllegalArgumentException("案由树超过最大层级");
            String ancestor=parent;
            for(int i=0;i<100;i++) {
                if(ancestor.equals(req.id())) throw new IllegalArgumentException("案由节点不能形成循环");
                CaseCause current=mapper.selectOne(new QueryWrapper<CaseCause>().eq("id",ancestor).eq("tenant_id",tenant).eq("delete_flag",0));
                if(current==null || "0".equals(current.getParentId())) break;
                ancestor=current.getParentId();
                if(i==99) throw new IllegalArgumentException("案由树超过最大层级");
            }
        }
        if(fresh) {
            node.setId(IdWorker.getIdStr()); node.setTenantId(tenant);
        } else {
            Map<String,Integer> descendants = listDescendantDepths(tenant, node.getId());
            if (!Objects.equals(node.getCauseCategory(),req.causeCategory()) && !descendants.isEmpty())
                throw new IllegalArgumentException("存在子节点时不能切换分类");
            if (!Objects.equals(node.getParentId(), parent) && !descendants.isEmpty()) {
                int maximumDepth = descendants.values().stream()
                        .mapToInt(Integer::intValue).max().orElse(0);
                if (level + maximumDepth > 100) throw new IllegalArgumentException("案由树超过最大层级");
                int levelDelta = level - node.getLevel();
                if (levelDelta != 0) {
                    named.update("UPDATE case_cause SET level=level+:delta,update_by=:actor,update_time=NOW() "
                                    + "WHERE tenant_id=:tenant AND id IN (:ids)",
                            Map.of("delta",levelDelta,"actor",ctx.getUsername(),"tenant",tenant,"ids",descendants.keySet()));
                }
            }
        }
        if (jdbc.queryForObject("SELECT COUNT(*) FROM case_cause WHERE tenant_id=? AND cause_code=? AND id<>?",
                Integer.class,tenant,req.causeCode().trim(),StringUtils.hasText(req.id())?req.id():"-") > 0)
            throw new IllegalArgumentException("案由编码已存在");
        node.setParentId(parent); node.setCauseCode(req.causeCode().trim()); node.setCauseName(req.causeName().trim());
        node.setCauseCategory(req.causeCategory()); node.setLevel(level); node.setSortOrder(req.sortOrder()); node.setStatus(req.status());
        EntityFillUtils.fillAuditFields(node,ctx,fresh);
        if(fresh) mapper.insert(node); else mapper.updateById(node);
        var result=new LinkedHashMap<String,Object>();
        result.put("id",node.getId()); result.put("parentId",parent); result.put("causeCode",node.getCauseCode());
        result.put("causeName",node.getCauseName()); result.put("causeCategory",node.getCauseCategory());
        result.put("level",level); result.put("sortOrder",node.getSortOrder()); result.put("status",node.getStatus());
        return result;
    }

    @Transactional(rollbackFor=Exception.class)
    public void delete(String id,RequestContext ctx) {
        String tenant=tenant(ctx);
        CaseCause node=mapper.selectOne(new QueryWrapper<CaseCause>().eq("id",id).eq("tenant_id",tenant)
                .eq("delete_flag",0).last("FOR UPDATE"));
        if(node==null) throw new IllegalArgumentException("案由节点不存在");
        requireEdit(node.getCauseCategory(), ctx);
        if(jdbc.queryForObject("SELECT COUNT(*) FROM case_cause WHERE tenant_id=? AND parent_id=? AND delete_flag=0",
                Integer.class,tenant,id)>0) throw new IllegalArgumentException("请先删除子节点");
        if(jdbc.queryForObject("SELECT COUNT(*) FROM case_record WHERE tenant_id=? AND delete_flag=0 AND (cause_id=? OR project_type_id=?)",
                Integer.class,tenant,id,id)>0) throw new IllegalArgumentException("节点已被案件引用，不能删除");
        EntityFillUtils.fillDeleteFields(node,ctx.getUsername());
        mapper.updateById(node);
    }

    /** 同一接口服务于办案选项和两个管理菜单，仅使用当前租户生效的授权。 */
    private Set<String> permissionCodes(RequestContext ctx) {
        Set<String> codes = new HashSet<>();
        for (Permission permission : users.getUserPermissionsInCurrentTenant(ctx.getUserId())) {
            codes.add(permission.getPerms());
        }
        return codes;
    }

    /** 写权限由节点所属目录决定，案件编辑权限仅用于办案。 */
    private void requireEdit(String category, RequestContext ctx) {
        String required = CaseRules.PROJECT.equals(category) ? CaseRules.PROJECT_TYPE_EDIT : CaseRules.CAUSE_EDIT;
        if (!permissionCodes(ctx).contains(required)) throw new PermissionDeniedException(required);
    }

    private String viewPermission(String category) {
        return CaseRules.PROJECT.equals(category) ? CaseRules.PROJECT_TYPE_VIEW : CaseRules.CAUSE_VIEW;
    }

    private String tenant(RequestContext ctx) {
        if (ctx == null || !StringUtils.hasText(ctx.getTenantId())
                || !ctx.getTenantId().equals(TenantContextHolder.getCurrentTenantId())) {
            throw new IllegalArgumentException("缺少有效的用户租户上下文");
        }
        return ctx.getTenantId();
    }

    /** 分层批量查找子节点，树结构变更时用于统一调整后代层级。 */
    private Map<String, Integer> listDescendantDepths(String tenant, String rootId) {
        Map<String, Integer> depths = new LinkedHashMap<>();
        Set<String> parents = Set.of(rootId);
        int depth = 0;
        while (!parents.isEmpty() && depth < 100) {
            List<String> children = named.queryForList(
                    "SELECT id FROM case_cause WHERE tenant_id=:tenant AND delete_flag=0 AND parent_id IN (:parents) FOR UPDATE",
                    Map.of("tenant",tenant,"parents",parents),String.class);
            if (children.isEmpty()) return depths;
            depth++;
            for (String child : children) depths.put(child,depth);
            parents = new LinkedHashSet<>(children);
        }
        if (!parents.isEmpty()) throw new IllegalArgumentException("案由树超过最大层级或结构异常");
        return depths;
    }

}

