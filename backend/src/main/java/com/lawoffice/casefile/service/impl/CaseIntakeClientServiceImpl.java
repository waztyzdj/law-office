package com.lawoffice.casefile.service.impl;

import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.casefile.entity.CaseIntakeClient;
import com.lawoffice.casefile.mapper.CaseIntakeClientMapper;
import com.lawoffice.casefile.service.ICaseIntakeClientService;
import com.lawoffice.casefile.vo.CaseIntakeClientVO;
import org.springframework.stereotype.Service;

@Service
public class CaseIntakeClientServiceImpl extends BaseServiceImpl<CaseIntakeClientMapper, CaseIntakeClient, CaseIntakeClientVO>
        implements ICaseIntakeClientService {
}
