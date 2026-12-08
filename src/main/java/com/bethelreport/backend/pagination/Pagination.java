package com.bethelreport.backend.pagination;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public final class Pagination {
  private Pagination() {
  }

  public static PageRequest request(int page, int size) {
    validate(page, size);
    return PageRequest.of(page, size, Sort.by("id"));
  }

  public static void validate(int page, int size) {
    validate(page, size, "Página deve ser >= 0 e tamanho entre 1 e 100.");
  }

  public static void validate(int page, int size, String errorMessage) {
    if (page < 0 || size < 1 || size > 100) {
      throw new IllegalArgumentException(errorMessage);
    }
  }
}
