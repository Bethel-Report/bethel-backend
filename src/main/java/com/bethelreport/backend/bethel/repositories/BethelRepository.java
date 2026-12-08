
package com.bethelreport.backend.bethel.repositories;

import com.bethelreport.backend.bethel.entities.Bethel;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BethelRepository
    extends
      JpaRepository<Bethel, Long>,
      JpaSpecificationExecutor<Bethel> {
  Optional<Bethel> findByNumber(Integer number);

  Optional<Bethel> findTopByOrderByNumberDesc();

  boolean existsByNumber(Integer number);

  List<Bethel> findByNameContainingIgnoreCase(String name);

  boolean existsByNameIgnoreCase(String name);

  default Page<Bethel> findByFilters(String name, Boolean active, Pageable pageable) {
    return findAll((root, query, builder) -> {
      List<Predicate> predicates = new ArrayList<>();
      predicates.add(builder.notEqual(root.get("id"), 1L));
      if (name != null) {
        predicates.add(builder.like(builder.lower(root.get("name")),
            builder.lower(builder.literal("%" + name + "%"))));
      }
      if (active != null) {
        predicates.add(builder.equal(root.get("active"), active));
      }
      return builder.and(predicates.toArray(Predicate[]::new));
    }, pageable);
  }
}
