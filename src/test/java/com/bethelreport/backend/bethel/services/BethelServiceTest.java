package com.bethelreport.backend.bethel.services;

import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import com.bethelreport.backend.bethel.dtos.BethelResponse;
import com.bethelreport.backend.bethel.dtos.ValidateBethelRequest;
import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.bethel.mappers.BethelMapper;
import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.pagination.Pagination;
import com.bethelreport.backend.permissions.services.PermissionService;
import com.bethelreport.backend.permissions.services.AuthorizationService;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.mapstruct.factory.Mappers;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BethelServiceTest {
  private BethelRepository repository;
  private PermissionService permissionService;
  private AuthorizationService authorizationService;
  private BethelService service;
  private BethelMapper mapper;

  @BeforeEach
  void setUp() {
    repository = mock(BethelRepository.class);
    permissionService = mock(PermissionService.class);
    authorizationService = mock(AuthorizationService.class);
    mapper = Mappers.getMapper(BethelMapper.class);
    when(authorizationService.canAssignRole(any(), any(), any())).thenReturn(true);
    when(authorizationService.isGrandeConselho(any())).thenReturn(true);
    service = new BethelService(repository, permissionService, authorizationService, mapper);
  }

  private ValidateBethelRequest createRequest() {
    return new ValidateBethelRequest(12, "  Lírios do Vale  ", LocalDate.of(2020, 5, 10),
        "  Alexandria  ", "  Rua Principal  ", "  bethel@example.com  ", "  Loja União  ");
  }

  private ValidateBethelRequest updateRequest(int number) {
    return new ValidateBethelRequest(number, "  Nome atualizado  ", LocalDate.of(2021, 2, 3),
        "  Natal  ", "  Rua Nova  ", "  novo@example.com  ", "  Loja Nova  ");
  }

  private Bethel entity(long id, int number, boolean active) {
    Bethel b = new Bethel();
    b.setId(id);
    b.setNumber(number);
    b.setName("Lírios do Vale");
    b.setFoundationDate(LocalDate.of(2020, 5, 10));
    b.setCity("Alexandria");
    b.setAddress("Rua Principal");
    b.setEmail("bethel@example.com");
    b.setSponsoringLodge("Loja União");
    b.setActive(active);
    return b;
  }

  private void saveReturnsArgument() {
    when(repository.save(any(Bethel.class))).thenAnswer(inv -> {
      Bethel b = inv.getArgument(0);
      if (b.getId() == null)
        b.setId(1L);
      return b;
    });
  }

  private void assertStatus(HttpStatus status, Runnable action) {
    ResponseStatusException ex = assertThrows(ResponseStatusException.class, action::run);
    assertEquals(status, ex.getStatusCode());
  }

  @Test
  void createsNormalizedBethelOnlyWhenAuthorizedAndNumberIsFree() {
    var request = createRequest();
    when(authorizationService.canAssignRole(any(), any(), any())).thenReturn(false);
    var denied = assertThrowsExactly(AccessDeniedException.class, () -> service.create(request));
    assertEquals("Você não tem permissão para gerenciar este Bethel", denied.getMessage());
    verifyNoInteractions(repository);

    when(authorizationService.canAssignRole(any(), any(), any())).thenReturn(true);
    saveReturnsArgument();
    BethelResponse result = service.create(request);
    assertEquals(1L, result.id());
    assertEquals(12, result.number());
    assertEquals("Lírios do Vale", result.name());
    assertEquals("Alexandria", result.city());
    assertEquals("Rua Principal", result.address());
    assertEquals("bethel@example.com", result.email());
    assertEquals("Loja União", result.sponsoringLodge());
    assertEquals(LocalDate.of(2020, 5, 10), result.foundationDate());
    assertTrue(result.active());

    when(repository.existsByNumber(12)).thenReturn(true);
    assertStatus(HttpStatus.CONFLICT, () -> service.create(request));
    verify(repository).save(any(Bethel.class));
  }

  @Test
  void listsAllWhenFilterIsNullOrBlank() {
    var pageable = Pagination.request(0, 20);
    when(repository.findByFilters(null, null, pageable)).thenReturn(
        new PageImpl<>(List.of(entity(1, 12, true), entity(2, 13, false)), pageable, 2));
    var unfiltered = service.findAll(null, null, pageable);
    assertEquals(List.of(12, 13), unfiltered.stream().map(BethelResponse::number).toList());
    assertEquals(unfiltered, service.findAll("  ", null, pageable));
  }

  @Test
  void listsByTrimmedName() {
    var pageable = Pagination.request(0, 20);
    when(repository.findByFilters("Lírios", null, pageable))
        .thenReturn(new PageImpl<>(List.of(entity(1, 12, true)), pageable, 1));
    assertEquals(12,
        service.findAll("  Lírios  ", null, pageable).getContent().getFirst().number());
  }

  @Test
  void missingBethelCannotBeReadOrChanged() {
    org.junit.jupiter.api.Assertions.assertAll(() -> assertMissing(() -> service.findById(999L)),
        () -> assertMissing(() -> service.update(999L, updateRequest(13))),
        () -> assertMissing(() -> service.activate(999L)),
        () -> assertMissing(() -> service.deactivate(999L)));
    verify(repository, never()).save(any());
    verifyNoInteractions(permissionService);
  }

  private void assertMissing(org.junit.jupiter.api.function.Executable action) {
    var error = assertThrows(ResponseStatusException.class, action);
    assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    assertEquals("Bethel não encontrado.", error.getReason());
  }

  @Test
  void updatesBethelOnlyWhenAuthorizedAndNewNumberIsFree() {
    Bethel original = entity(1, 12, false);
    var request = updateRequest(13);
    when(authorizationService.canAssignRole(any(), any(), any())).thenReturn(false);
    var denied = assertThrowsExactly(AccessDeniedException.class,
        () -> service.update(1L, request));
    assertEquals("Você não tem permissão para gerenciar este Bethel", denied.getMessage());
    assertEquals(12, original.getNumber());
    verifyNoInteractions(repository);

    when(authorizationService.canAssignRole(any(), any(), any())).thenReturn(true);
    when(repository.findById(1L)).thenReturn(Optional.of(original));
    when(repository.existsByNumber(13)).thenReturn(true);
    assertStatus(HttpStatus.CONFLICT, () -> service.update(1L, request));
    assertEquals(12, original.getNumber());
    verify(repository, never()).save(any());

    when(repository.existsByNumber(13)).thenReturn(false);
    saveReturnsArgument();
    BethelResponse result = service.update(1L, request);
    assertEquals(13, result.number());
    assertEquals("Nome atualizado", result.name());
    assertEquals("Natal", result.city());
    assertEquals("Rua Nova", result.address());
    assertEquals("novo@example.com", result.email());
    assertEquals("Loja Nova", result.sponsoringLodge());
    assertEquals(LocalDate.of(2021, 2, 3), result.foundationDate());
    assertFalse(result.active());
  }

  @Test
  void updatesDetailsWhileKeepingCurrentNumber() {
    when(repository.findById(1L)).thenReturn(Optional.of(entity(1, 12, true)));
    saveReturnsArgument();
    lenient().when(repository.existsByNumber(12)).thenReturn(true);

    BethelResponse result = service.update(1L, updateRequest(12));

    assertEquals(12, result.number());
    assertEquals("Nome atualizado", result.name());
  }

  @Test
  void deactivatesAndReactivatesBethelWithoutReactivatingPermissions() {
    Bethel original = entity(1, 12, true);
    when(repository.findById(1L)).thenReturn(Optional.of(original));
    saveReturnsArgument();

    assertFalse(service.deactivate(1L).active());
    assertFalse(original.isActive());
    assertTrue(service.activate(1L).active());
    assertTrue(original.isActive());
    assertEquals(12, service.findById(1L).number());
    verify(permissionService).deactivateByBethelId(1L);
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void rejectsStateChangesWithoutGlobalAuthority(boolean activate) {
    when(authorizationService.isGrandeConselho(any())).thenReturn(false);

    assertThrows(AccessDeniedException.class, () -> {
      if (activate) {
        service.activate(1L);
      } else {
        service.deactivate(1L);
      }
    });
    verify(repository, never()).findById(any());
    verify(repository, never()).save(any());
    verifyNoInteractions(permissionService);
  }

}
