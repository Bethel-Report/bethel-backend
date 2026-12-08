package com.bethelreport.backend.transactions.repositories;

import com.bethelreport.backend.transactions.entities.FinancialTransaction;
import com.bethelreport.backend.transactions.entities.TransactionType;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository
    extends
      JpaRepository<FinancialTransaction, Long>,
      JpaSpecificationExecutor<FinancialTransaction> {
  @Query("""
      SELECT new com.bethelreport.backend.transactions.repositories.TransactionTotals(
          COALESCE(SUM(CASE WHEN t.type = RECEITA THEN t.amount ELSE 0 END), 0),
          COALESCE(SUM(CASE WHEN t.type = DESPESA THEN t.amount ELSE 0 END), 0))
      FROM FinancialTransaction t
      WHERE (:bethelId IS NULL OR t.bethel.id = :bethelId)
        AND (:type IS NULL OR t.type = :type)
        AND (CAST(:startDate AS LocalDate) IS NULL OR t.transactionDate >= :startDate)
        AND (CAST(:endDate AS LocalDate) IS NULL OR t.transactionDate <= :endDate)
      """)
  TransactionTotals sumByFilters(@Param("bethelId") Long bethelId,
      @Param("type") TransactionType type, @Param("startDate") LocalDate startDate,
      @Param("endDate") LocalDate endDate);

  Optional<FinancialTransaction> findByIdAndBethelId(Long id, Long bethelId);
}
