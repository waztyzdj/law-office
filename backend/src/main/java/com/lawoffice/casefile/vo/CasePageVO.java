package com.lawoffice.casefile.vo;

import com.lawoffice.framework.vo.PageVO;
import java.util.List;
import java.util.Map;
import lombok.Getter;

@Getter
public class CasePageVO extends PageVO<CaseRecordVO> {
    private final Map<String, Long> typeCounts;

    public CasePageVO(List<CaseRecordVO> records, long total, long pageNum, long pageSize, Map<String, Long> typeCounts) {
        super(records, total, pageNum, pageSize);
        this.typeCounts = typeCounts;
    }
}
