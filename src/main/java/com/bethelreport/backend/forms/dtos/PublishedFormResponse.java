package com.bethelreport.backend.forms.dtos;

import java.time.LocalDate;

public record PublishedFormResponse(Long id, String name, String description, Integer referenceYear,
    LocalDate openingDate, LocalDate closingDate, boolean openForResponses) {
}
