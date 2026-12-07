package com.lawoffice.casefile.service.impl;

import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.casefile.entity.CaseChangeRecord;
import com.lawoffice.casefile.mapper.CaseChangeRecordMapper;
import com.lawoffice.casefile.service.ICaseChangeRecordService;
import com.lawoffice.casefile.vo.CaseChangeRecordVO;
import org.springframework.stereotype.Service;

@Service
public class CaseChangeRecordServiceImpl extends BaseServiceImpl<CaseChangeRecordMapper, CaseChangeRecord, CaseChangeRecordVO>
        implements ICaseChangeRecordService {
}
