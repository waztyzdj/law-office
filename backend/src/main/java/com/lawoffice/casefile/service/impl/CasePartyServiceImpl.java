package com.lawoffice.casefile.service.impl;

import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.casefile.entity.CaseParty;
import com.lawoffice.casefile.mapper.CasePartyMapper;
import com.lawoffice.casefile.service.ICasePartyService;
import com.lawoffice.casefile.vo.CasePartyVO;
import org.springframework.stereotype.Service;

@Service
public class CasePartyServiceImpl extends BaseServiceImpl<CasePartyMapper, CaseParty, CasePartyVO>
        implements ICasePartyService {
}
