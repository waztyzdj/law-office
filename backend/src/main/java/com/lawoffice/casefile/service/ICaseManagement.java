package com.lawoffice.casefile.service;

import com.lawoffice.casefile.req.CaseRequest.*;
import com.lawoffice.casefile.vo.CasePageVO;
import com.lawoffice.framework.dto.RequestContext;
import java.util.*;

public interface ICaseManagement {
    /** 分页返回当前操作者可见的案件。 */
    CasePageVO page(Page req, RequestContext ctx);
    /** 返回案件及脱敏关系快照。 */
    Map<String,Object> detail(String id, RequestContext ctx);
    /** 首次保存时分配案件编号并将当前登录人设为主办律师，后续保存校验版本。 */
    Map<String,Object> save(Draft req, RequestContext ctx);
    /** 仅删除可编辑草稿。 */
    void delete(Change req, RequestContext ctx);
    /** 办理中由授权管理员调整参与人并留痕。 */
    void changeMembers(Members req, RequestContext ctx);
    /** 整批追加已验证的导入行。 */
    void append(Change req,List<Party> rows,RequestContext ctx);
    /** 查询可见案件的变更历史。 */
    List<Map<String,Object>> history(String id, RequestContext ctx);
}
