package com.bethelreport.backend.transactions;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.bethel.repositories.BethelRepository;
import com.bethelreport.backend.permissions.services.AuthorizationService;
import com.bethelreport.backend.transactions.dtos.TransactionRequest;
import com.bethelreport.backend.transactions.entities.FinancialTransaction;
import com.bethelreport.backend.transactions.entities.TransactionType;
import com.bethelreport.backend.transactions.mappers.TransactionMapperImpl;
import com.bethelreport.backend.transactions.repositories.TransactionRepository;
import com.bethelreport.backend.transactions.repositories.TransactionTotals;
import com.bethelreport.backend.transactions.services.TransactionService;
import com.bethelreport.backend.users.entities.User;
import com.bethelreport.backend.users.repositories.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class TransactionServiceTest {
  private final TransactionRepository repository = mock(TransactionRepository.class);
  private final BethelRepository bethels = mock(BethelRepository.class);
  private final UserRepository users = mock(UserRepository.class);
  private final AuthorizationService authorization = mock(AuthorizationService.class);
  private final TransactionService service = new TransactionService(repository, bethels, users,
      authorization, new TransactionMapperImpl());
  private final JwtAuthenticationToken actor = new JwtAuthenticationToken(Jwt
      .withTokenValue("token").header("alg", "none").claim("email", "member@example.test").build());

  @Test
  void updatesTransactionWithoutChangingIdentityOwnershipOrCreationTime() {
    var bethel = new Bethel();
    bethel.setId(10L);
    var author = new User();
    author.setId(7L);
    var input = new TransactionRequest(TransactionType.RECEITA, BigDecimal.ONE,
        LocalDate.of(2026, 1, 1), "Contribution");
    assertThrowsExactly(org.springframework.security.access.AccessDeniedException.class,
        () -> service.create(10L, input, actor));
    verifyNoInteractions(repository, bethels, users);

    when(authorization.canManageBethel(10L, actor)).thenReturn(true);
    when(bethels.findById(10L)).thenReturn(Optional.of(bethel));
    when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(author));
    when(repository.save(any(FinancialTransaction.class))).thenAnswer(call -> {
      FinancialTransaction saved = call.getArgument(0);
      if (saved.getId() == null) {
        saved.setId(15L);
      }
      return saved;
    });

    var created = service.create(10L, input, actor);
    assertEquals(10L, created.bethelId());
    assertEquals(7L, created.userId());
    assertEquals(BigDecimal.ONE, created.amount());
    assertNotNull(created.createdAt());
    assertNotNull(created.updatedAt());

    var persisted = ArgumentCaptor.forClass(FinancialTransaction.class);
    verify(repository).save(persisted.capture());
    var previousUpdate = LocalDateTime.of(2000, 1, 1, 0, 0);
    persisted.getValue().setUpdatedAt(previousUpdate);
    when(repository.findByIdAndBethelId(15L, 10L)).thenReturn(Optional.of(persisted.getValue()));
    var changes = new TransactionRequest(TransactionType.DESPESA, new BigDecimal("25.50"),
        LocalDate.of(2026, 1, 2), " Material ");

    when(authorization.canManageBethel(10L, actor)).thenReturn(false);
    var denied = assertThrowsExactly(
        org.springframework.security.access.AccessDeniedException.class,
        () -> service.update(10L, 15L, changes, actor));
    assertEquals("Sem permissão para gerenciar as finanças deste Bethel.", denied.getMessage());
    assertEquals(input.amount(), persisted.getValue().getAmount());
    verify(repository).save(any(FinancialTransaction.class));

    when(authorization.canManageBethel(10L, actor)).thenReturn(true);
    var updated = service.update(10L, 15L, changes, actor);

    assertEquals(created.id(), updated.id());
    assertEquals(created.bethelId(), updated.bethelId());
    assertEquals(created.userId(), updated.userId());
    assertEquals(created.createdAt(), updated.createdAt());
    assertNotNull(updated.updatedAt());
    assertNotEquals(previousUpdate, updated.updatedAt());
    assertEquals(TransactionType.DESPESA, updated.type());
    assertEquals(new BigDecimal("25.50"), updated.amount());
    assertEquals(LocalDate.of(2026, 1, 2), updated.transactionDate());
    assertEquals("Material", updated.description());
  }

  @Test
  void returnsTotalsAndPageMetadataForAnInclusiveDateFilter() {
    var date = LocalDate.of(2026, 1, 1);
    var page = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "transactionDate", "id"));
    var item = new FinancialTransaction();
    item.setId(15L);
    item.setType(TransactionType.RECEITA);
    item.setAmount(new BigDecimal("50.00"));
    item.setTransactionDate(date);
    item.setDescription("Receita");
    var bethel = new Bethel();
    bethel.setId(10L);
    item.setBethel(bethel);
    var author = new User();
    author.setId(7L);
    item.setAuthor(author);

    when(authorization.canManageBethel(10L, actor)).thenReturn(true);
    when(bethels.existsById(10L)).thenReturn(true);
    when(repository.sumByFilters(10L, TransactionType.RECEITA, date, date))
        .thenReturn(new TransactionTotals(new BigDecimal("50.00"), BigDecimal.ZERO));
    when(repository.findAll(any(org.springframework.data.jpa.domain.Specification.class), eq(page)))
        .thenReturn(new PageImpl<>(List.of(item), page, 7), Page.empty(page));

    var result = service.list(10L, TransactionType.RECEITA, date, date, 1, 2, actor);
    assertEquals(new BigDecimal("50.00"), result.totalIncome());
    assertEquals(BigDecimal.ZERO, result.totalExpenses());
    assertEquals(1, result.number());
    assertEquals(2, result.size());
    assertEquals(7, result.totalElements());
    assertEquals(4, result.totalPages());
    assertEquals(1, result.content().size());
    var transaction = result.content().getFirst();
    assertEquals(15L, transaction.id());
    assertEquals(10L, transaction.bethelId());
    assertEquals(7L, transaction.userId());
    assertEquals("Receita", transaction.description());

    var empty = service.list(10L, TransactionType.RECEITA, date, date, 1, 2, actor);
    assertTrue(empty.content().isEmpty());
    assertEquals(0, empty.totalElements());
    assertEquals(0, empty.totalPages());
    assertEquals(2, empty.size());
  }
}
