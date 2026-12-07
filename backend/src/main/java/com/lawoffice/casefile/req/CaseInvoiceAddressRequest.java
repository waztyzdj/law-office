package com.lawoffice.casefile.req;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CaseInvoiceAddressRequest(
        @Size(max=64) String id,
        @NotBlank @Size(max=64) String caseId,
        @NotBlank @Size(max=100) String recipientName,
        @NotBlank @Pattern(regexp="1\\d{10}") String recipientPhone,
        @NotBlank @Size(max=64) String province,
        @NotBlank @Size(max=64) String city,
        @NotBlank @Size(max=64) String district,
        @NotBlank @Size(max=255) String detailAddress,
        @Size(max=20) String postalCode,
        Boolean defaultFlag) {}
