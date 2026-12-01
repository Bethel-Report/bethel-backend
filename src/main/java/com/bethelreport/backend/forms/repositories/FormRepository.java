package com.bethelreport.backend.forms.repositories;

import com.bethelreport.backend.forms.entities.Form;
import com.bethelreport.backend.forms.entities.FormStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FormRepository extends JpaRepository<Form, Long> {
  Page<Form> findAllByOrderByReferenceYearDescIdDesc(Pageable pageable);

  Page<Form> findByStatusAndActiveTrueOrderByReferenceYearDescIdDesc(FormStatus status,
      Pageable pageable);

  Optional<Form> findByIdAndStatusAndActiveTrue(Long id, FormStatus status);
}
