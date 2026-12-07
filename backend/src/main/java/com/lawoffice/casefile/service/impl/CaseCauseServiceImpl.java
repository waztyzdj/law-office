package com.lawoffice.casefile.service.impl;

import com.lawoffice.framework.service.impl.BaseServiceImpl;
import com.lawoffice.casefile.entity.CaseCause;
import com.lawoffice.casefile.mapper.CaseCauseMapper;
import com.lawoffice.casefile.service.ICaseCauseService;
import com.lawoffice.casefile.vo.CaseCauseVO;
import org.springframework.stereotype.Service;

@Service
public class CaseCauseServiceImpl extends BaseServiceImpl<CaseCauseMapper, CaseCause, CaseCauseVO>
        implements ICaseCauseService {
}
