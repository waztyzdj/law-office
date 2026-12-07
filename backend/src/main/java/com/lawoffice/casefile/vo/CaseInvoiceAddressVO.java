package com.lawoffice.casefile.vo;

import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class CaseInvoiceAddressVO {
    private String id;
    private String recipientName;
    private String recipientPhone;
    private String province;
    private String city;
    private String district;
    private String detailAddress;
    private String postalCode;
    private Boolean defaultFlag;
}
