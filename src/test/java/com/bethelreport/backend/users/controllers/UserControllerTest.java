package com.bethelreport.backend.users.controllers;

import com.bethelreport.backend.web.ControllerSliceTest;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bethelreport.backend.pagination.Pagination;
import com.bethelreport.backend.bethel.entities.Bethel;
import com.bethelreport.backend.permissions.entities.Permission;
import com.bethelreport.backend.permissions.entities.Role;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.users.dtos.CreateUserRequest;
import com.bethelreport.backend.users.dtos.UpdateUserRequest;
import com.bethelreport.backend.users.dtos.UserFilters;
import com.bethelreport.backend.users.dtos.UserProfileResponse;
import com.bethelreport.backend.users.dtos.UserProfileResponse.PermissionInfo;
import com.bethelreport.backend.users.dtos.UserResponse;
import com.bethelreport.backend.users.services.AdmissionService;
import com.bethelreport.backend.users.services.UserService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@ControllerSliceTest
class UserControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper objectMapper;

  @Autowired
  private UserService userService;

  @Autowired
  private AdmissionService admissionService;

  @Autowired
  private PermissionRepository permissionRepository;

  @BeforeEach
  void setUp() {
    when(admissionService.admittedUser(any())).thenReturn(true);
    Permission councilPermission = new Permission();
    councilPermission.setRole(Role.CONSELHO_DE_BETHEL);
    Bethel bethel = new Bethel();
    bethel.setId(10L);
    councilPermission.setBethel(bethel);
    when(permissionRepository.findByUserEmail("council@example.com"))
        .thenReturn(java.util.Optional.of(councilPermission));
  }

  private org.springframework.test.web.servlet.request.RequestPostProcessor councilJwt() {
    return jwt().jwt(token -> token.claim("email", "council@example.com"));
  }

  @Test
  void getAuthenticatedUserReturnsOk() throws Exception {
    UserProfileResponse profile = new UserProfileResponse(1L, "council@example.com", "Council User",
        LocalDate.of(1990, 1, 1), true, "City", "Address", false, false, false, false,
        new PermissionInfo(Role.CONSELHO_DE_BETHEL, 10L, "Bethel Test"));

    when(userService.getAuthenticatedUser(any(Authentication.class))).thenReturn(profile);

    mockMvc.perform(get("/api/users/me").with(councilJwt())).andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(1))
        .andExpect(jsonPath("$.email").value("council@example.com"))
        .andExpect(jsonPath("$.permission.role").value("CONSELHO_DE_BETHEL"))
        .andExpect(jsonPath("$.permission.bethelId").value(10))
        .andExpect(jsonPath("$.permission.bethelName").value("Bethel Test"));
  }

  @Test
  void getAuthenticatedUserWithoutPermissionReturnsOk() throws Exception {
    UserProfileResponse profile = new UserProfileResponse(1L, "council@example.com", "Council User",
        LocalDate.of(1990, 1, 1), true, "City", "Address", false, false, false, false, null);

    when(userService.getAuthenticatedUser(any(Authentication.class))).thenReturn(profile);

    mockMvc.perform(get("/api/users/me").with(councilJwt())).andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(1)).andExpect(jsonPath("$.permission").doesNotExist());
  }

  @Test
  void createUserReturnsCreated() throws Exception {
    CreateUserRequest request = new CreateUserRequest("user@example.com", "Test User",
        LocalDate.of(1990, 1, 1), "City", "Address", false, false, false, false);
    UserResponse response = userResponse(1L, "user@example.com", true);

    when(userService.createUser(any(CreateUserRequest.class))).thenReturn(response);

    mockMvc
        .perform(post("/api/users").with(councilJwt()).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1))
        .andExpect(jsonPath("$.email").value("user@example.com"))
        .andExpect(jsonPath("$.active").value(true));
  }

  @Test
  void rejectsInvalidUserWritePayloads() throws Exception {
    assertAll(() -> assertAll("create user with invalid data returns bad request", () -> {
      CreateUserRequest invalid = new CreateUserRequest("", "", null, "", "", false, false, false,
          false);

      mockMvc
          .perform(post("/api/users").with(councilJwt()).contentType(MediaType.APPLICATION_JSON)
              .content(objectMapper.writeValueAsString(invalid)))
          .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").exists());
    }), () -> assertAll("update user with invalid data returns bad request", () -> {
      UpdateUserRequest invalid = new UpdateUserRequest("", "", null, "", "", false, false, false,
          false);

      mockMvc
          .perform(put("/api/users/1").with(councilJwt()).contentType(MediaType.APPLICATION_JSON)
              .content(objectMapper.writeValueAsString(invalid)))
          .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").exists());
    }));
  }

  @Test
  void listUsersBindsFiltersAndHidesRequesterWithoutChangingTotals() throws Exception {
    var pageable = Pagination.request(1, 2);
    var filters = new UserFilters("example.com", 99L, false, Role.MEMBRO_ATIVO);
    when(userService.listUsers(filters, pageable))
        .thenReturn(new PageImpl<>(List.of(userResponse(7L, "council@example.com", true),
            userResponse(8L, "member@example.com", false)), pageable, 5));

    mockMvc
        .perform(get("/api/users").param("page", "1").param("size", "2")
            .param("email", "example.com").param("bethelId", "99").param("status", "false")
            .param("profile", "MEMBRO_ATIVO").with(councilJwt()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
        .andExpect(jsonPath("$.content[0].id").value(8))
        .andExpect(jsonPath("$.content[0].email").value("member@example.com"))
        .andExpect(jsonPath("$.number").value(1)).andExpect(jsonPath("$.size").value(2))
        .andExpect(jsonPath("$.totalElements").value(5))
        .andExpect(jsonPath("$.totalPages").value(3));
  }

  @Test
  void getUserByIdReturnsOk() throws Exception {
    when(userService.getUserById(eq(1L), any(Authentication.class)))
        .thenReturn(userResponse(1L, "a@example.com", true));

    mockMvc.perform(get("/api/users/1").with(councilJwt())).andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(1));
  }

  @Test
  void updateUserReturnsOk() throws Exception {
    UpdateUserRequest request = new UpdateUserRequest("updated@example.com", "Updated",
        LocalDate.of(1995, 5, 5), "New City", "New Addr", true, false, true, false);
    UserResponse response = userResponse(1L, "updated@example.com", true);

    when(userService.updateUser(eq(1L), any(UpdateUserRequest.class), any(Authentication.class)))
        .thenReturn(response);

    mockMvc
        .perform(put("/api/users/1").with(councilJwt()).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("updated@example.com"));
  }

  @Test
  void activateUserReturnsOk() throws Exception {
    when(userService.activateUser(eq(1L), any(Authentication.class)))
        .thenReturn(userResponse(1L, "a@example.com", true));

    mockMvc.perform(patch("/api/users/1/activate").with(councilJwt())).andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(true));
  }

  @Test
  void deactivateUserReturnsOk() throws Exception {
    when(userService.deactivateUser(eq(1L), any(Authentication.class)))
        .thenReturn(userResponse(1L, "a@example.com", false));

    mockMvc.perform(patch("/api/users/1/deactivate").with(councilJwt())).andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));
  }

  @Test
  void grandCouncilCanReadAnyUser() throws Exception {
    Permission grandCouncilPermission = new Permission();
    grandCouncilPermission.setRole(Role.GRANDE_CONSELHO);
    when(permissionRepository.findByUserEmail("gc@example.com"))
        .thenReturn(java.util.Optional.of(grandCouncilPermission));
    when(userService.getUserById(eq(999L), any(Authentication.class)))
        .thenReturn(userResponse(999L, "any-bethel@example.com", true));

    mockMvc
        .perform(
            get("/api/users/999").with(jwt().jwt(token -> token.claim("email", "gc@example.com"))))
        .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("any-bethel@example.com"));
  }

  @Test
  void councilCannotUpdateUserFromAnotherBethel() throws Exception {
    UpdateUserRequest request = new UpdateUserRequest("updated@example.com", "Updated",
        LocalDate.of(1995, 5, 5), "New City", "New Addr", true, false, true, false);
    when(userService.updateUser(eq(2L), any(UpdateUserRequest.class), any(Authentication.class)))
        .thenThrow(new AccessDeniedException("Você não pode administrar este usuário."));

    mockMvc
        .perform(put("/api/users/2").with(councilJwt()).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("Forbidden"));
  }

  private UserResponse userResponse(Long id, String email, boolean active) {
    return new UserResponse(id, email, "Test User", LocalDate.of(1990, 1, 1), active, "City",
        "Address", false, false, false, false);
  }
}
