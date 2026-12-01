package com.bethelreport.backend.pagination;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public final class Pagination {
  private Pagination() {
  }

  public static PageRequest request(int page, int size) {
    if (page < 0 || size < 1 || size > 100) {
      throw new IllegalArgumentException("Página deve ser >= 0 e tamanho entre 1 e 100.");
    }
    return PageRequest.of(page, size, Sort.by("id"));
  }
}
