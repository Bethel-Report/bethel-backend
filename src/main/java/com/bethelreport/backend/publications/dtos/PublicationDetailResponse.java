package com.bethelreport.backend.publications.dtos;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.List;

public record PublicationDetailResponse(@JsonUnwrapped PublicationResponse publication,
    List<Target> targetBethelIds, List<Target> targetUserIds) {

  public record Target(Long id, String name) {
  }
}
