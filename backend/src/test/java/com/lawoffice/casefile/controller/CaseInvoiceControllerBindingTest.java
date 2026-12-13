package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.req.CaseInvoiceRequest;
import com.lawoffice.casefile.service.ICaseInvoiceService;
import com.lawoffice.framework.config.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.WebDataBinder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CaseInvoiceControllerBindingTest {
    private final CaseInvoiceController controller = new CaseInvoiceController(null, null);

    @Test
    void bindsSpaceSeparatedAndIsoInvoiceIssueTimes() {
        WebDataBinder binder = new WebDataBinder(null);
        controller.initBinder(binder);

        LocalDateTime expected = LocalDateTime.of(2026, 12, 8, 23, 49, 40);

        assertEquals(expected, binder.convertIfNecessary("2026-12-08 23:49:40", LocalDateTime.class));
        assertEquals(expected, binder.convertIfNecessary("2026-12-08T23:49:40", LocalDateTime.class));
    }

    @Test
    void acceptsIssueInfoWithMultipartFileAndLegacyJson() throws Exception {
        var invoices = mock(ICaseInvoiceService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new CaseInvoiceController(invoices, null)).build();
        var fields = new CaseInvoiceRequest.IssueInfo("invoice-a", 2L, "INV-001", "personal",
                LocalDateTime.of(2026, 12, 9, 12, 0));
        var file = new MockMultipartFile("file", "invoice.pdf", "application/pdf", new byte[]{1});
        String endpoint = "/case/finance/invoice/issue";

        mvc.perform(multipart(endpoint).file(file).param("id", "invoice-a").param("revision", "2")
                .param("invoiceNumber", "INV-001").param("ticketType", "personal")
                .param("issuedAt", "2026-12-09 12:00:00")).andExpect(status().isOk());
        verify(invoices).updateIssueInfo(eq(fields), same(file), any());

        mvc.perform(post(endpoint).contentType(MediaType.APPLICATION_JSON).content("""
                {"id":"invoice-a","revision":2,"invoiceNumber":"INV-001","ticketType":"personal",
                 "issuedAt":"2026-12-09T12:00:00"}
                """)).andExpect(status().isOk());
        verify(invoices).updateIssueInfo(eq(fields), isNull(), any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void acceptsReviewWhenTheOptionalPaymentDateIsOmittedOrEmpty(String paidAt) throws Exception {
        var invoices = mock(ICaseInvoiceService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new CaseInvoiceController(invoices, null))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        var file = new MockMultipartFile("file", "invoice.pdf", "application/pdf", new byte[]{1});
        var request = multipart("/case/finance/invoice/review").file(file)
                .param("id", "invoice-a").param("revision", "2")
                .param("result", "approve").param("invoiceNumber", "INV-001")
                .param("ticketType", "company").param("issuedAt", "2026-12-13 12:30:45")
                .param("paid", "false").param("receiptIds", "");
        if (paidAt != null) request.param("paidAt", paidAt);

        mvc.perform(request).andExpect(status().isOk());

        var input = ArgumentCaptor.forClass(CaseInvoiceRequest.Review.class);
        verify(invoices).review(input.capture(), same(file), any());
        assertEquals("invoice-a", input.getValue().id());
        assertEquals(2L, input.getValue().revision());
        assertEquals("approve", input.getValue().result());
        assertEquals(LocalDateTime.of(2026, 12, 13, 12, 30, 45), input.getValue().issuedAt());
        assertEquals(Boolean.FALSE, input.getValue().paid());
        assertNull(input.getValue().paidAt());
        assertEquals(List.of(), input.getValue().receiptIds());
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-13 12:30:45", "2026-12-13T12:30:45"})
    void bindsReviewDatesAndReceiptIdsWithTheUploadedInvoice(String issuedAt) throws Exception {
        var invoices = mock(ICaseInvoiceService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new CaseInvoiceController(invoices, null))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        var file = new MockMultipartFile("file", "invoice.pdf", "application/pdf", new byte[]{1});

        mvc.perform(multipart("/case/finance/invoice/review").file(file)
                .param("id", "invoice-a").param("revision", "2").param("result", "approve")
                .param("invoiceNumber", "INV-001").param("ticketType", "company")
                .param("issuedAt", issuedAt).param("paid", "true").param("payer", "付款人")
                .param("paidAt", "2026-12-12").param("email", "finance@example.com")
                .param("receiptIds", "receipt-a", "receipt-b"))
                .andExpect(status().isOk());

        var input = ArgumentCaptor.forClass(CaseInvoiceRequest.Review.class);
        verify(invoices).review(input.capture(), same(file), any());
        var review = input.getValue();
        assertEquals("invoice-a", review.id());
        assertEquals(2L, review.revision());
        assertEquals("approve", review.result());
        assertEquals("INV-001", review.invoiceNumber());
        assertEquals("company", review.ticketType());
        assertEquals(LocalDateTime.of(2026, 12, 13, 12, 30, 45), review.issuedAt());
        assertEquals(Boolean.TRUE, review.paid());
        assertEquals("付款人", review.payer());
        assertEquals(LocalDate.of(2026, 12, 12), review.paidAt());
        assertEquals("finance@example.com", review.email());
        assertEquals(List.of("receipt-a", "receipt-b"), review.receiptIds());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "not-a-date"})
    void rejectsInvalidReviewPaymentDatesBeforeCallingTheService(String paidAt) throws Exception {
        var invoices = mock(ICaseInvoiceService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new CaseInvoiceController(invoices, null))
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        mvc.perform(multipart("/case/finance/invoice/review")
                .param("id", "invoice-a").param("revision", "2").param("result", "reject")
                .param("paidAt", paidAt))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(invoices);
    }
}
