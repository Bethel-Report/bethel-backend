package com.bethelreport.backend.storage;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.minio.*;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class MinioStorageTest {
  @Test
  void reportsMissingCredentialsAndClientFailuresAsUnavailable() throws Exception {
    var storage = new MinioStorage("http://localhost:9000", "", "", "files");
    var client = mock(MinioClient.class);
    ReflectionTestUtils.setField(storage, "client", client);
    var failure = new IllegalStateException("MinIO unavailable");
    when(client.bucketExists(any(BucketExistsArgs.class))).thenThrow(failure);
    when(client.getObject(any(GetObjectArgs.class))).thenThrow(failure);
    doThrow(failure).when(client).removeObject(any(RemoveObjectArgs.class));

    assertAll(
        () -> assertUnavailable(failure,
            () -> storage.upload("key", new ByteArrayInputStream(new byte[]{1}), 1,
                "application/octet-stream")),
        () -> assertUnavailable(failure, () -> storage.download("key")),
        () -> assertUnavailable(failure, () -> storage.delete("key")));
    verify(client, never()).putObject(any(PutObjectArgs.class));

    for (String[] credentials : new String[][]{{"access", " "}, {" ", "secret"}}) {
      var unconfigured = new MinioStorage("http://localhost:9000", credentials[0], credentials[1],
          "files");
      var error = assertThrowsExactly(ResponseStatusException.class,
          () -> unconfigured.download("key"), credentials[0] + "/" + credentials[1]);
      assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
      assertEquals("Armazenamento de arquivos não configurado.", error.getReason());
    }
  }

  private void assertUnavailable(IllegalStateException cause,
      org.junit.jupiter.api.function.Executable action) {
    var error = assertThrowsExactly(ResponseStatusException.class, action);
    assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
    assertSame(cause, error.getCause());
  }
}
