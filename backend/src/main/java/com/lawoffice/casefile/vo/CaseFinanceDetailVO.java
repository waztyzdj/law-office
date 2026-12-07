package com.lawoffice.casefile.vo;

import lombok.Getter;
import lombok.Setter;
import java.util.List;

/** 待确认收款与已入账交易分开返回，汇总仅包含已确认流水。 */
@Getter @Setter
public class CaseFinanceDetailVO {
    private String caseId;
    private Long revision;
    private CaseFinanceSummaryVO summary;
    private List<CaseFinanceTransactionVO> transactions;
    private List<CaseFinanceTransactionVO> pendingTransactions;
    private List<CaseFinanceTransactionVO> approvedTransactions;
    private List<CaseFinanceTransactionVO> pendingReceipts;
    private List<CaseFinanceTransactionVO> rejectedTransactions;
    private List<CaseInvoiceVO> invoices;
    private boolean canSubmitReceipt;
    private boolean canSubmitTransaction;
    private boolean canSubmitAdjustment;
    private boolean canConfirmReceipt;
    private boolean canReviewTransaction;
    private boolean canCompleteTransaction;
    private boolean canCompleteReservePayment;
    private boolean limitedFinanceView;
    private boolean canViewFinancialTotals;
    private String currentUserId;
}
