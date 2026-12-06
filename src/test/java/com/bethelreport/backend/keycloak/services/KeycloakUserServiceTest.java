package com.bethelreport.backend.keycloak.services;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.bethelreport.backend.keycloak.client.KeycloakAdminClient;
import com.bethelreport.backend.keycloak.dtos.KeycloakUserRequest;
import java.util.List;
import org.junit.jupiter.api.Test;

class KeycloakUserServiceTest {
  @Test
  void propagatesProvisioningFailureWithoutSendingInvitation() {
    var client = mock(KeycloakAdminClient.class);
    var service = new KeycloakUserService(client);
    var email = "member@example.test";
    var request = new KeycloakUserRequest(email, email, "First", "Last", true, false,
        List.of("VERIFY_EMAIL", "UPDATE_PASSWORD"));
    when(client.findUsersByEmail(email)).thenReturn(List.of());
    var failure = new IllegalStateException("Keycloak unavailable");
    when(client.createUser(request)).thenThrow(failure);

    assertSame(failure, assertThrowsExactly(IllegalStateException.class,
        () -> service.provisionUser(email, "First", "Last")));
    var calls = inOrder(client);
    calls.verify(client).findUsersByEmail(email);
    calls.verify(client).createUser(request);
    verifyNoMoreInteractions(client);
  }
}
