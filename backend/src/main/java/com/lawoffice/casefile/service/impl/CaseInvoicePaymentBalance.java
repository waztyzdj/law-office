package com.lawoffice.casefile.service.impl;

import com.lawoffice.casefile.entity.CaseInvoice;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** 分配明细与支付登记共用退票后的应付余额和分类限额。 */
record CaseInvoicePaymentBalance(BigDecimal remainingRegular, BigDecimal remainingReserve) {
    static CaseInvoicePaymentBalance of(BigDecimal payable, BigDecimal reserve, BigDecimal regularPaid, BigDecimal reservePaid) {
        BigDecimal totalRemaining = payable.subtract(regularPaid).subtract(reservePaid).max(BigDecimal.ZERO);
        return new CaseInvoicePaymentBalance(
                payable.subtract(reserve).subtract(regularPaid).min(totalRemaining).max(BigDecimal.ZERO),
                reserve.subtract(reservePaid).min(totalRemaining).max(BigDecimal.ZERO));
    }

    /** 已完成退票按票面剩余比例冲减应付金额，以分为最小单位。 */
    static BigDecimal afterVoids(CaseInvoice invoice, BigDecimal amount, BigDecimal voided) {
        if (amount == null) return BigDecimal.ZERO;
        if (invoice == null || invoice.getInvoiceAmount() == null || invoice.getInvoiceAmount().signum() <= 0
                || voided == null || voided.signum() <= 0) return amount;
        BigDecimal remaining = invoice.getInvoiceAmount().subtract(voided).max(BigDecimal.ZERO);
        return amount.multiply(remaining).divide(invoice.getInvoiceAmount(), 2, RoundingMode.HALF_UP);
    }
}
