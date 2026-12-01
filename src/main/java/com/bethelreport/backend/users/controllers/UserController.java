package com.bethelreport.backend.users.controllers;

import com.bethelreport.backend.pagination.PageResponse;
import com.bethelreport.backend.pagination.Pagination;
import com.bethelreport.backend.security.annotations.CanManageUsers;
import com.bethelreport.backend.users.dtos.CreateUserRequest;
import com.bethelreport.backend.users.dtos.UpdateUserRequest;
import com.bethelreport.backend.users.dtos.UserFilters;
import com.bethelreport.backend.users.dtos.UserProfileResponse;
import com.bethelreport.backend.users.dtos.UserResponse;
import com.bethelreport.backend.users.services.UserService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {
  private final UserService userService;

  public UserController(UserService userService) {
    this.userService = userService;
  }

  @CanManageUsers
  @PostMapping
  public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(userService.createUser(request));
  }

  @GetMapping("/me")
  public ResponseEntity<UserProfileResponse> getAuthenticatedUser(Authentication authentication) {
    return ResponseEntity.ok(userService.getAuthenticatedUser(authentication));
  }

  @CanManageUsers
  @GetMapping
  public PageResponse<UserResponse> listUsers(@ModelAttribute UserFilters filter,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
      @AuthenticationPrincipal Jwt jwt) {
    Page<UserResponse> users = userService.listUsers(filter, Pagination.request(page, size));
    String requesterEmail = jwt.getClaimAsString("email");
    List<UserResponse> content = users.getContent().stream()
        .filter(user -> !user.email().equals(requesterEmail))
        .toList();
    return new PageResponse<>(content, users.getNumber(), users.getSize(), users.getTotalElements(),
        users.getTotalPages());
  }

  @CanManageUsers
  @GetMapping("/{id}")
  public ResponseEntity<UserResponse> getUserById(@PathVariable Long id,
      Authentication authentication) {
    return ResponseEntity.ok(userService.getUserById(id, authentication));
  }

  @CanManageUsers
  @PutMapping("/{id}")
  public ResponseEntity<UserResponse> updateUser(@PathVariable Long id,
      @Valid @RequestBody UpdateUserRequest request, Authentication authentication) {
    return ResponseEntity.ok(userService.updateUser(id, request, authentication));
  }

  @CanManageUsers
  @PatchMapping("/{id}/activate")
  public ResponseEntity<UserResponse> activateUser(@PathVariable Long id,
      Authentication authentication) {
    return ResponseEntity.ok(userService.activateUser(id, authentication));
  }

  @CanManageUsers
  @PatchMapping("/{id}/deactivate")
  public ResponseEntity<UserResponse> deactivateUser(@PathVariable Long id,
      Authentication authentication) {
    return ResponseEntity.ok(userService.deactivateUser(id, authentication));
  }

  @DeleteMapping("me/delete")
  public ResponseEntity<Void> deleteOwnAccount(Authentication authentication) {
    userService.deleteOwnAccount(authentication);

    return ResponseEntity.noContent().build();
  }

}
