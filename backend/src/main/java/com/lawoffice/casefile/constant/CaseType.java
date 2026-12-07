package com.lawoffice.casefile.constant;

/** 案件类型及其编号前缀。 */
public enum CaseType {
    CRIMINAL("criminal", "刑"),
    CIVIL("civil", "民"),
    ADMINISTRATIVE("administrative", "行政"),
    ARBITRATION("arbitration", "仲裁"),
    NON_LITIGATION("non_litigation", "非诉"),
    LEGAL_ADVISER("legal_adviser", "咨询"),
    BID_ENTRY("bid_entry", "投标入库");

    private final String code;
    private final String prefix;

    CaseType(String code, String prefix) {
        this.code = code;
        this.prefix = prefix;
    }

    public String code() {
        return code;
    }

    public String prefix() {
        return prefix;
    }
}
