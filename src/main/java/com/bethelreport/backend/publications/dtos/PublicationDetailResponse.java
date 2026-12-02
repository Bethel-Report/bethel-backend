package com.bethelreport.backend.publications.dtos;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.List;

public record PublicationDetailResponse(@JsonUnwrapped PublicationResponse publication,
    @JsonInclude(JsonInclude.Include.NON_NULL) List<Target> targetBethelIds,
    @JsonInclude(JsonInclude.Include.NON_NULL) List<Target> targetUserIds) {

  public record Target(Long id, String name) {
  }
}
