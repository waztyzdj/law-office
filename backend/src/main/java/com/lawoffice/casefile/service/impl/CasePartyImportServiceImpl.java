package com.lawoffice.casefile.service.impl;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.lawoffice.casefile.req.CaseRequest.Party;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.service.ICaseManagement;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.casefile.service.ICasePartyImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
public class CasePartyImportServiceImpl implements ICasePartyImportService {
    private static final int MAX_ROWS=1000;
    private static final List<String> HEADERS=List.of("当事人角色","主体类型","姓名或组织名称","证件类型","证件号码","统一社会信用代码");

    private final ICaseManagement management;

    /** 使用流式解析并在读取超过上限时立即中止，校验全部行后一次性写库。 */
    @Override
    public void importFile(String id,Long revision,MultipartFile file,RequestContext ctx) {
        if (file==null || file.isEmpty() || file.getSize()>5L*1024*1024) throw new IllegalArgumentException("导入文件不能为空且不能超过5MB");
        String name=file.getOriginalFilename();
        if (name==null || !(name.toLowerCase(Locale.ROOT).endsWith(".xlsx") || name.toLowerCase(Locale.ROOT).endsWith(".xls")))
            throw new IllegalArgumentException("仅支持Excel文件");
        var rows=new ArrayList<Party>();
        try (var input = file.getInputStream()) {
            EasyExcel.read(input,new AnalysisEventListener<Map<Integer,String>>() {

            @Override public void invokeHeadMap(Map<Integer,String> head,AnalysisContext context) {
                var headers=new HashMap<Integer,String>();
                head.forEach((index,value)->headers.put(index,value==null?"":value.trim()));
                if (headers.size()<HEADERS.size()) throw new IllegalArgumentException("当事人模板表头不完整");
                for (int i=0;i<HEADERS.size();i++) if (!HEADERS.get(i).equals(headers.get(i)))
                    throw new IllegalArgumentException("请使用案件当事人导入模板");
            }
            @Override public void invoke(Map<Integer,String> data,AnalysisContext context) {
                if (rows.size()>=MAX_ROWS) throw new IllegalArgumentException("单次最多导入1000行");
                String role=value(data,0);
                String partyType=value(data,1);
                if (!StringUtils.hasText(role) && data.values().stream().noneMatch(StringUtils::hasText)) return;
                Party party = new Party(null, role, partyType, value(data,2), value(data,3), value(data,4), value(data,5));
                rows.add(party);
                int rowNumber = context.readRowHolder().getRowIndex() + 1;
                if (role == null || !CaseRules.PARTY_ROLES.contains(role)
                        || partyType == null || !CaseRules.PARTY_TYPES.contains(partyType)) {
                    throw new IllegalArgumentException("第" + rowNumber + "行的当事人角色或主体类型无效");
                }
                if (!StringUtils.hasText(party.partyName())) throw new IllegalArgumentException("第" + rowNumber + "行缺少名称");
            }
            @Override public void doAfterAllAnalysed(AnalysisContext context) {}
        }).headRowNumber(1).sheet().doRead();
        } catch (java.io.IOException ex) { throw new IllegalArgumentException("导入文件读取失败",ex); }
        if (rows.isEmpty()) throw new IllegalArgumentException("导入文件没有有效数据");
        management.append(new com.lawoffice.casefile.req.CaseRequest.Change(id,revision),rows,ctx);
    }

    private static String value(Map<Integer,String> row,int index) {
        String value=row.get(index);
        return value==null?null:value.trim();
    }

    @Override
    public void downloadTemplate(HttpServletResponse response) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String name=URLEncoder.encode("案件当事人导入模板.xlsx",StandardCharsets.UTF_8);
        response.setHeader("Content-Disposition","attachment;filename*=UTF-8''"+name);
        response.setHeader("Access-Control-Expose-Headers","Content-Disposition");
        EasyExcel.write(response.getOutputStream(),PartyTemplateRow.class).sheet("当事人").doWrite(Collections.emptyList());
    }

    public static class PartyTemplateRow {
        @com.alibaba.excel.annotation.ExcelProperty("当事人角色")
        private String role;
        @com.alibaba.excel.annotation.ExcelProperty("主体类型")
        private String type;
        @com.alibaba.excel.annotation.ExcelProperty("姓名或组织名称")
        private String name;
        @com.alibaba.excel.annotation.ExcelProperty("证件类型")
        private String idType;
        @com.alibaba.excel.annotation.ExcelProperty("证件号码")
        private String idNo;
        @com.alibaba.excel.annotation.ExcelProperty("统一社会信用代码")
        private String creditCode;

        public String getRole(){return role;} public void setRole(String v){role=v;}
        public String getType(){return type;} public void setType(String v){type=v;}
        public String getName(){return name;} public void setName(String v){name=v;}
        public String getIdType(){return idType;} public void setIdType(String v){idType=v;}
        public String getIdNo(){return idNo;} public void setIdNo(String v){idNo=v;}
        public String getCreditCode(){return creditCode;} public void setCreditCode(String v){creditCode=v;}
    }
}


