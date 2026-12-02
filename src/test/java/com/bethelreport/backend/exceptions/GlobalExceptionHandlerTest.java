package com.bethelreport.backend.exceptions;

import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import jakarta.persistence.EntityNotFoundException;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

class GlobalExceptionHandlerTest {
  @ParameterizedTest(name = "{0} returns {2}")
  @MethodSource("errors")
  void translatesExceptionIntoExactHttpContract(String scenario, RuntimeException exception,
      int code, String body) throws Exception {
    standaloneSetup(new FailingEndpoint(exception))
        .setControllerAdvice(new GlobalExceptionHandler()).build().perform(get("/failure"))
        .andExpect(status().is(code))
        .andExpect(content().json(body, org.springframework.test.json.JsonCompareMode.STRICT));
  }

  static Stream<Arguments> errors() {
    return Stream.of(
        arguments("upload above limit", new MaxUploadSizeExceededException(1), 413,
            error(413, "Arquivo excede o limite permitido.")),
        arguments("invalid credentials", new BadCredentialsException("internal detail"), 401,
            securityError(401, "Unauthorized", "Autenticação necessária.")),
        arguments("authorization denied", new AccessDeniedException("internal detail"), 403,
            securityError(403, "Forbidden", "Acesso não permitido.")),
        arguments("missing entity", new EntityNotFoundException("Entidade ausente"), 404,
            error(404, "Entidade ausente")),
        arguments("invalid argument", new IllegalArgumentException("Usuário inativo"), 400,
            error(400, "Usuário inativo")),
        arguments("invalid state", new IllegalStateException("Perfil já associado"), 409,
            error(409, "Perfil já associado")),
        arguments("constraint conflict", new DataIntegrityViolationException("unique user_id"), 409,
            error(409, "Vínculo duplicado ou conflitante")),
        arguments("missing user", new UserNotFoundException(99L), 404,
            error(404, "Usuário não encontrado com id: 99")),
        arguments("missing invitation", new InvitationNotFoundException(99L), 404,
            error(404, "Convite não encontrado com id: 99")),
        arguments("duplicate email", new DuplicateEmailException("taken@example.test"), 409,
            error(409, "E-mail já cadastrado: taken@example.test")),
        arguments("unreadable body",
            new HttpMessageNotReadableException("internal detail",
                new MockHttpInputMessage(new byte[0])),
            400, error(400, "Corpo da requisição inválido")));
  }

  private static String error(int status, String message) {
    return """
        {"status":%d,"message":"%s"}
        """.formatted(status, message);
  }

  private static String securityError(int status, String error, String message) {
    return """
        {"status":%d,"error":"%s","message":"%s"}
        """.formatted(status, error, message);
  }

  @RestController
  static class FailingEndpoint {
    private final RuntimeException exception;

    FailingEndpoint(RuntimeException exception) {
      this.exception = exception;
    }

    @GetMapping("/failure")
    void fail() {
      throw exception;
    }
  }
}
