package com.lawoffice.casefile.service.impl;

import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.casefile.entity.CaseIntakeFee;
import com.lawoffice.casefile.mapper.CaseIntakeFeeMapper;
import com.lawoffice.casefile.service.ICaseIntakeFeeService;
import com.lawoffice.casefile.vo.CaseIntakeFeeVO;
import org.springframework.stereotype.Service;

@Service
public class CaseIntakeFeeServiceImpl extends BaseServiceImpl<CaseIntakeFeeMapper, CaseIntakeFee, CaseIntakeFeeVO>
        implements ICaseIntakeFeeService {
}
