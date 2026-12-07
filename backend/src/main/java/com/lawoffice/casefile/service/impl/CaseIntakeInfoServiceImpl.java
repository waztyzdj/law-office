package com.lawoffice.casefile.service.impl;

import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.casefile.entity.CaseIntakeInfo;
import com.lawoffice.casefile.mapper.CaseIntakeInfoMapper;
import com.lawoffice.casefile.service.ICaseIntakeInfoService;
import com.lawoffice.casefile.vo.CaseIntakeInfoVO;
import org.springframework.stereotype.Service;

@Service
public class CaseIntakeInfoServiceImpl extends BaseServiceImpl<CaseIntakeInfoMapper, CaseIntakeInfo, CaseIntakeInfoVO>
        implements ICaseIntakeInfoService {
}
