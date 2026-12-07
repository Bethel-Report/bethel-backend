package com.bethelreport.backend.pagination;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

class PaginationTest {
  @ParameterizedTest
  @CsvSource({"-1, 1", "0, 0", "0, 101"})
  void rejectsValuesOutsideTheLimits(int page, int size) {
    var error = assertThrows(IllegalArgumentException.class, () -> Pagination.request(page, size));
    assertEquals("Página deve ser >= 0 e tamanho entre 1 e 100.", error.getMessage());
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 100})
  void acceptsPageSizeBoundariesWithDefaultOrder(int size) {
    assertEquals(PageRequest.of(0, size, Sort.by("id")), Pagination.request(0, size));
  }
}
