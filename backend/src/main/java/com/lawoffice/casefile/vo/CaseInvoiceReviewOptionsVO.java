package com.lawoffice.casefile.vo;

import lombok.Getter;
import lombok.Setter;
import java.util.List;

/** 财务审核时补充开票信息所需的当前有效合同和未关联收费选项。 */
@Getter
@Setter
public class CaseInvoiceReviewOptionsVO {
    private List<CaseInvoiceOptionsVO.Contract> contracts;
    private List<CaseInvoiceOptionsVO.Receipt> unlinkedReceipts;
    private List<CaseInvoiceAddressVO> addresses;
}
