package com.bethelreport.backend.forms.controllers;

import com.bethelreport.backend.forms.dtos.CloneFormRequest;
import com.bethelreport.backend.forms.dtos.CreateFormRequest;
import com.bethelreport.backend.forms.dtos.FormResponse;
import com.bethelreport.backend.forms.dtos.PublishedFormDetailsResponse;
import com.bethelreport.backend.forms.dtos.PublishedFormResponse;
import com.bethelreport.backend.forms.dtos.UpdateFormRequest;
import com.bethelreport.backend.forms.services.FormService;
import com.bethelreport.backend.pagination.PageResponse;
import com.bethelreport.backend.pagination.Pagination;
import com.bethelreport.backend.security.annotations.GrandeConselhoOnly;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/forms")
public class FormController {
  private final FormService formService;

  public FormController(FormService formService) {
    this.formService = formService;
  }

  @GrandeConselhoOnly
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public FormResponse create(@Valid @RequestBody CreateFormRequest request) {
    return formService.create(request);
  }

  @GrandeConselhoOnly
  @GetMapping
  public PageResponse<FormResponse> findAll(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return PageResponse.from(formService.findAll(Pagination.request(page, size)));
  }

  @GetMapping("/published")
  @PreAuthorize("@authorizationService.hasRole(authentication, "
      + "T(com.bethelreport.backend.permissions.entities.Role).CONSELHO_DE_BETHEL)")
  public PageResponse<PublishedFormResponse> findPublished(
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return PageResponse.from(formService.findPublished(Pagination.request(page, size)));
  }

  @GetMapping("/published/{id}")
  @PreAuthorize("@authorizationService.hasRole(authentication, "
      + "T(com.bethelreport.backend.permissions.entities.Role).CONSELHO_DE_BETHEL)")
  public PublishedFormDetailsResponse findPublishedById(@PathVariable Long id) {
    return formService.findPublishedById(id);
  }

  @GrandeConselhoOnly
  @GetMapping("/{id}")
  public FormResponse findById(@PathVariable Long id) {
    return formService.findById(id);
  }

  @GrandeConselhoOnly
  @PutMapping("/{id}")
  public FormResponse update(@PathVariable Long id, @Valid @RequestBody UpdateFormRequest request) {
    return formService.update(id, request);
  }

  @GrandeConselhoOnly
  @PostMapping("/{id}/clone")
  @ResponseStatus(HttpStatus.CREATED)
  public FormResponse clone(@PathVariable Long id, @Valid @RequestBody CloneFormRequest request) {
    return formService.clone(id, request);
  }

  @GrandeConselhoOnly
  @PatchMapping("/{id}/publish")
  public FormResponse publish(@PathVariable Long id) {
    return formService.publish(id);
  }

  @GrandeConselhoOnly
  @PatchMapping("/{id}/close")
  public FormResponse close(@PathVariable Long id) {
    return formService.close(id);
  }
}
