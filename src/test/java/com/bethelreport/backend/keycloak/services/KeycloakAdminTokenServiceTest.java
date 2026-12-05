package com.bethelreport.backend.keycloak.services;

import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import com.bethelreport.backend.keycloak.config.KeycloakAdminProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class KeycloakAdminTokenServiceTest {
  @Test
  void rejectsTokenResponseWithoutAccessToken() {
    var properties = new KeycloakAdminProperties("http://keycloak.test", "bethel", "client",
        "secret");
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    var service = new KeycloakAdminTokenService(properties);
    ReflectionTestUtils.setField(service, "restClient", builder.build());
    server.expect(requestTo("http://keycloak.test/realms/bethel/protocol/openid-connect/token"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().string("grant_type=client_credentials"))
        .andRespond(withSuccess("{\"expires_in\":60}", MediaType.APPLICATION_JSON));

    assertThrowsExactly(IllegalStateException.class, service::getAccessToken);
    server.verify();
  }
}
