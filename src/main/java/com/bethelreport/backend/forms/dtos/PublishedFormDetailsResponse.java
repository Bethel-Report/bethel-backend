package com.bethelreport.backend.forms.dtos;

import java.util.List;

public record PublishedFormDetailsResponse(PublishedFormResponse form,
    List<FormFieldResponse> fields) {
}
