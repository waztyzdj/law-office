package com.lawoffice.casefile.service.impl;

import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.service.ICaseRecordService;
import com.lawoffice.casefile.vo.CaseRecordVO;
import org.springframework.stereotype.Service;

@Service
public class CaseRecordServiceImpl extends BaseServiceImpl<CaseRecordMapper, CaseRecord, CaseRecordVO>
        implements ICaseRecordService {
}
