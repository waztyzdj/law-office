package com.lawoffice.casefile.controller;

import com.lawoffice.casefile.req.CaseInvoiceRequest;
import com.lawoffice.casefile.service.ICaseInvoiceService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.WebDataBinder;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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
}
