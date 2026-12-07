package com.lawoffice.casefile.service.impl;

import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.casefile.entity.CaseUserRelation;
import com.lawoffice.casefile.mapper.CaseUserRelationMapper;
import com.lawoffice.casefile.service.ICaseUserRelationService;
import com.lawoffice.casefile.vo.CaseUserRelationVO;
import org.springframework.stereotype.Service;

@Service
public class CaseUserRelationServiceImpl extends BaseServiceImpl<CaseUserRelationMapper, CaseUserRelation, CaseUserRelationVO>
        implements ICaseUserRelationService {
}
