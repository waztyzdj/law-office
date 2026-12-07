package com.lawoffice.casefile.service.impl;

import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.casefile.entity.CasePartyRelation;
import com.lawoffice.casefile.mapper.CasePartyRelationMapper;
import com.lawoffice.casefile.service.ICasePartyRelationService;
import com.lawoffice.casefile.vo.CasePartyRelationVO;
import org.springframework.stereotype.Service;

@Service
public class CasePartyRelationServiceImpl extends BaseServiceImpl<CasePartyRelationMapper, CasePartyRelation, CasePartyRelationVO>
        implements ICasePartyRelationService {
}
