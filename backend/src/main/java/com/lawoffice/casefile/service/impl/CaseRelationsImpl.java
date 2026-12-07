package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.req.CaseRequest.*;
import com.lawoffice.casefile.service.ICaseRelations;
import com.lawoffice.framework.dto.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import java.util.*;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.stream.Collectors;
import static com.lawoffice.casefile.constant.CaseRules.*;

@Service
@RequiredArgsConstructor
public class CaseRelationsImpl implements ICaseRelations {
    private static final int[] ID_CARD_WEIGHTS = {7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2};
    private static final char[] ID_CARD_CHECKS = {'1','0','X','9','8','7','6','5','4','3','2'};
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public void members(CaseRecord row, List<Member> input, RequestContext ctx) {
        if (input.size()!=new HashSet<>(input).size()) throw new IllegalArgumentException("同一角色的用户重复");
        for (String single : List.of(LEAD, SALES)) {
            if (input.stream().filter(m -> single.equals(m.relationType())).count()>1)
                throw new IllegalArgumentException("主办律师和业务员分别只能选择一人");
        }
        if (input.stream().anyMatch(m -> !MEMBERS.contains(m.relationType())
                || (SOURCE.equals(m.relationType()) && !PUBLIC_SOURCE.equals(row.getSourceType()))))
            throw new IllegalArgumentException("人员角色与案源类型不匹配");
        String tenant=row.getTenantId(), id=row.getId(), actor=ctx.getUsername();
        Set<String> ids=input.stream().map(Member::userId).collect(Collectors.toSet());
        record UserName(String id, String account, String name) {}
        Map<String,UserName> users=new HashMap<>();
        if (!ids.isEmpty()) {
            named.query("""
                    SELECT u.id,u.username,u.realname FROM sys_user u JOIN sys_user_tenant t ON t.user_id=u.id
                    WHERE t.tenant_id=:tenant AND t.status='1' AND t.delete_flag=0 AND u.delete_flag=0
                      AND u.status=1 AND u.id IN (:ids)
                    """, Map.of("tenant",tenant,"ids",ids), (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                var user=new UserName(rs.getString(1),rs.getString(2),rs.getString(3));
                users.put(user.id(),user);
            });
            if (!users.keySet().equals(ids)) throw new IllegalArgumentException("参与人必须是当前租户有效用户");
        }
        jdbc.update("UPDATE case_user_relation SET delete_flag=1,delete_time=NOW(),delete_by=? WHERE tenant_id=? AND case_id=? AND delete_flag=0",actor,tenant,id);
        int sort=0;
        for (Member m : input) {
            var u=users.get(m.userId());
            // 同一关系始终复用原行，避免软删、重加、再次软删时违反唯一键。
            int restored=jdbc.update("""
                    UPDATE case_user_relation SET delete_flag=0,delete_by=NULL,delete_time=NULL,update_time=NOW(),
                    update_by=?,sort_order=?,username_snapshot=?,user_name_snapshot=?
                    WHERE tenant_id=? AND case_id=? AND user_id=? AND relation_type=? AND delete_flag=1
                    """,actor,sort,u.account(),u.name(),tenant,id,u.id(),m.relationType());
            if (restored==0) jdbc.update("""
                    INSERT INTO case_user_relation(id,tenant_id,case_id,user_id,relation_type,sort_order,
                    username_snapshot,user_name_snapshot,create_time,create_by) VALUES(?,?,?,?,?,?,?,?,NOW(),?)
                    """,IdWorker.getIdStr(),tenant,id,u.id(),m.relationType(),sort,u.account(),u.name(),actor);
            sort++;
        }
    }

    public void parties(CaseRecord row, List<Party> input, boolean append, RequestContext ctx) {
        String tenant=row.getTenantId(), id=row.getId(), actor=ctx.getUsername();
        Set<String> existing=new HashSet<>(jdbc.queryForList(
                "SELECT id FROM case_party WHERE tenant_id=? AND case_id=? AND delete_flag=0",String.class,tenant,id));
        if (append && existing.size()+input.size()>1000) throw new IllegalArgumentException("每案最多1000名当事人");
        Set<String> retained=new HashSet<>();
        Set<List<String>> roles=new HashSet<>();
        Map<String,List<String>> profiles=new HashMap<>();
        if (!append) jdbc.update("UPDATE case_party_relation SET delete_flag=1,delete_time=NOW(),delete_by=? WHERE tenant_id=? AND case_id=? AND delete_flag=0",actor,tenant,id);
        int sort=append ? jdbc.queryForObject("SELECT COALESCE(MAX(sort_order)+1,0) FROM case_party_relation WHERE tenant_id=? AND case_id=? AND delete_flag=0",Integer.class,tenant,id) : 0;
        for (Party p : input) {
            String partyName = p.partyName() == null ? "" : p.partyName().trim();
            String idType = trimToNull(p.idType());
            String idNo = trimToNull(p.idNo());
            String creditCode = trimToNull(p.unifiedSocialCreditCode());
            validateParty(p,row,idType,idNo,creditCode);
            boolean fresh=!StringUtils.hasText(p.id());
            String pid=fresh ? IdWorker.getIdStr() : p.id();
            if (!fresh && (append || !existing.contains(pid))) throw new IllegalArgumentException("当事人不属于当前案件");
            if (!roles.add(List.of(pid,p.relationType()))) throw new IllegalArgumentException("当事人角色重复");
            var profile=Arrays.asList(partyName,p.partyType(),idType,idNo,creditCode);
            var prior=profiles.putIfAbsent(pid,profile);
            if (prior!=null && !prior.equals(profile)) throw new IllegalArgumentException("同一主体的资料必须一致");
            if (fresh) {
                jdbc.update("""
                        INSERT INTO case_party(id,tenant_id,case_id,party_type,party_name,id_type,id_no,
                        unified_social_credit_code,create_by,create_time) VALUES(?,?,?,?,?,?,?,?,?,NOW())
                        """,pid,tenant,id,p.partyType(),partyName,idType,idNo,creditCode,actor);
            } else {
                // 编辑详情不回传证件原文，字段省略时保留原值。切换主体类型时清除不适用的识别信息。
                jdbc.update("""
                        UPDATE case_party SET party_type=?,party_name=?,id_type=?,id_no=IF(?='person',COALESCE(?,id_no),NULL),
                        unified_social_credit_code=IF(?='person',NULL,COALESCE(?,unified_social_credit_code)),update_by=?,update_time=NOW()
                        WHERE id=? AND tenant_id=? AND case_id=?
                        """,p.partyType(),partyName,idType,p.partyType(),idNo,p.partyType(),creditCode,actor,pid,tenant,id);
            }
            retained.add(pid);
            int restored=jdbc.update("""
                    UPDATE case_party_relation SET delete_flag=0,delete_by=NULL,delete_time=NULL,sort_order=?,
                    relation_name_snapshot=?,update_by=?,update_time=NOW() WHERE tenant_id=? AND case_id=?
                    AND party_id=? AND relation_type=? AND delete_flag=1
                    """,sort,partyName,actor,tenant,id,pid,p.relationType());
            if (restored==0) jdbc.update("""
                    INSERT INTO case_party_relation(id,tenant_id,case_id,party_id,relation_type,relation_name_snapshot,
                    sort_order,create_by,create_time) VALUES(?,?,?,?,?,?,?,?,NOW())
                    """,IdWorker.getIdStr(),tenant,id,pid,p.relationType(),partyName,sort,actor);
            sort++;
        }
        existing.removeAll(retained);
        if (!append && !existing.isEmpty()) named.update("""
                UPDATE case_party SET delete_flag=1,delete_by=:actor,delete_time=NOW()
                WHERE tenant_id=:tenant AND case_id=:id AND id IN (:removed)
                """,Map.of("actor",actor,"tenant",tenant,"id",id,"removed",existing));
    }

    /** 刑事专属角色和个人、机构证件不能混用。 */
    private void validateParty(Party p, CaseRecord row, String idType, String idNo, String creditCode) {
        if (!StringUtils.hasText(p.relationType()) || !StringUtils.hasText(p.partyType())
                || !PARTY_ROLES.contains(p.relationType()) || !PARTY_TYPES.contains(p.partyType())
                || ("criminal_suspect".equals(p.relationType()) && !"criminal".equals(row.getCaseType())))
            throw new IllegalArgumentException("当事人类型或角色不适用");
        if (!StringUtils.hasText(p.partyName()) || p.partyName().trim().length() > 200
                || (idType != null && idType.length() > 32)
                || (idNo != null && idNo.length() > 256)
                || (creditCode != null && creditCode.length() > 64))
            throw new IllegalArgumentException("当事人名称或证件信息格式不正确");
        if ("person".equals(p.partyType()) && !StringUtils.hasText(idType))
            throw new IllegalArgumentException("个人当事人请选择证件类型");
        if ("person".equals(p.partyType()) ? StringUtils.hasText(creditCode)
                : StringUtils.hasText(idNo) || StringUtils.hasText(idType))
            throw new IllegalArgumentException("证件信息与主体类型不符");
        if ("person".equals(p.partyType()) && StringUtils.hasText(idNo) && isIdentityCardType(idType)
                && !isValidChineseIdentityNumber(idNo))
            throw new IllegalArgumentException("身份证号码格式不正确");
    }

    /** 对非空身份证号校验日期与校验位，兼容15位旧证号码。 */
    private boolean isValidChineseIdentityNumber(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        String identityNumber = normalized;
        if (normalized.matches("\\d{15}")) {
            String base = normalized.substring(0, 6) + "19" + normalized.substring(6);
            identityNumber = base + identityCheckCharacter(base);
        }
        if (!identityNumber.matches("\\d{17}[\\dX]")) return false;
        try {
            LocalDate.of(Integer.parseInt(identityNumber.substring(6, 10)),
                    Integer.parseInt(identityNumber.substring(10, 12)),
                    Integer.parseInt(identityNumber.substring(12, 14)));
        } catch (DateTimeException | NumberFormatException ex) {
            return false;
        }
        return identityNumber.charAt(17) == identityCheckCharacter(identityNumber.substring(0, 17));
    }

    /** 计算居民身份证的模11校验位。 */
    private char identityCheckCharacter(String first17) {
        int weightedSum = 0;
        for (int index = 0; index < ID_CARD_WEIGHTS.length; index++) {
            weightedSum += Character.digit(first17.charAt(index), 10) * ID_CARD_WEIGHTS[index];
        }
        return ID_CARD_CHECKS[weightedSum % ID_CARD_CHECKS.length];
    }

    private boolean isIdentityCardType(String idType) {
        return idType != null && Set.of("id_card", "身份证", "居民身份证").contains(idType);
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    public Map<String,Object> read(CaseRecord row) {
        var members=jdbc.queryForList("""
                SELECT user_id AS userId,relation_type AS relationType,user_name_snapshot AS userName
                FROM case_user_relation WHERE tenant_id=? AND case_id=? AND delete_flag=0 ORDER BY sort_order,id
                """,row.getTenantId(),row.getId());
        var parties=jdbc.queryForList("""
                SELECT p.id,p.party_type AS partyType,p.party_name AS partyName,p.id_type AS idType,
                IF(p.id_no IS NULL,NULL,CONCAT('****',IF(CHAR_LENGTH(p.id_no)>4,RIGHT(p.id_no,4),''))) AS maskedIdNo,
                IF(p.unified_social_credit_code IS NULL,NULL,CONCAT('****',IF(CHAR_LENGTH(p.unified_social_credit_code)>4,RIGHT(p.unified_social_credit_code,4),''))) AS maskedCreditCode,
                r.relation_type AS relationType FROM case_party_relation r JOIN case_party p
                ON p.id=r.party_id AND p.tenant_id=r.tenant_id AND p.case_id=r.case_id AND p.delete_flag=0
                WHERE r.tenant_id=? AND r.case_id=? AND r.delete_flag=0 ORDER BY r.sort_order,r.id
                """,row.getTenantId(),row.getId());
        return Map.of("members",members,"parties",parties);
    }

    /** 提交时重验当前有效主体和租户成员，不能沿用草稿保存时的关系快照。 */
    public void requireSubmittable(CaseRecord row) {
        var roles=jdbc.queryForList("SELECT r.relation_type FROM case_party_relation r JOIN case_party p "
                        + "ON p.id=r.party_id AND p.tenant_id=r.tenant_id AND p.case_id=r.case_id "
                        + "WHERE r.tenant_id=? AND r.case_id=? AND r.delete_flag=0 AND p.delete_flag=0",
                String.class,row.getTenantId(),row.getId());
        List<String> missing = new ArrayList<>();
        if (!roles.contains("entrusting")) missing.add("委托人");
        if (!roles.contains("relative_opponent")) missing.add("利益相对方");
        if ("criminal".equals(row.getCaseType()) && !roles.contains("criminal_suspect"))
            missing.add("犯罪嫌疑人");
        if (!missing.isEmpty())
            throw new IllegalArgumentException("提交前请添加：" + String.join("、", missing));
        int lead=jdbc.queryForObject("SELECT COUNT(*) FROM case_user_relation r JOIN sys_user u ON u.id=r.user_id "
                        + "JOIN sys_user_tenant t ON t.user_id=u.id AND t.tenant_id=r.tenant_id "
                        + "WHERE r.tenant_id=? AND r.case_id=? AND r.relation_type=? AND r.delete_flag=0 "
                        + "AND u.delete_flag=0 AND u.status=1 AND t.delete_flag=0 AND t.status='1'",
                Integer.class,row.getTenantId(),row.getId(),LEAD);
        if (lead!=1) throw new IllegalArgumentException("提交前须指定一名主办律师");
    }
}
