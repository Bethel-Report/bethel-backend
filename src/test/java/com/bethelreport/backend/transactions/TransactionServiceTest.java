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
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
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
  void createsWithScopedBethelAndAuthenticatedAuthor() {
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
    when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

    service.create(10L, input, actor);

    var saved = ArgumentCaptor.forClass(FinancialTransaction.class);
    verify(repository).save(saved.capture());
    assertSame(bethel, saved.getValue().getBethel());
    assertSame(author, saved.getValue().getAuthor());
    assertEquals(BigDecimal.ONE, saved.getValue().getAmount());
  }

  @Test
  void forwardsInclusiveFiltersAndPaginationToTheRepository() {
    var date = LocalDate.of(2026, 1, 1);
    var page = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "transactionDate", "id"));
    when(authorization.canManageBethel(10L, actor)).thenReturn(true);
    when(bethels.existsById(10L)).thenReturn(true);
    when(repository.sumByFilters(10L, TransactionType.RECEITA, date, date))
        .thenReturn(new TransactionTotals(BigDecimal.ONE, BigDecimal.ZERO));
    when(repository.findAll(any(org.springframework.data.jpa.domain.Specification.class), eq(page)))
        .thenReturn(Page.empty(page));

    service.list(10L, TransactionType.RECEITA, date, date, 0, 20, actor);

    verify(repository).sumByFilters(10L, TransactionType.RECEITA, date, date);
    verify(repository).findAll(any(org.springframework.data.jpa.domain.Specification.class),
        eq(page));
  }
}
