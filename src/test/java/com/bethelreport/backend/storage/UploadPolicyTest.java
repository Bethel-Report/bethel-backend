package com.bethelreport.backend.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class UploadPolicyTest {
  @ParameterizedTest
  @CsvSource({"'', 1MB", "pdf, 0B"})
  void rejectsUploadsWhenFormatsOrSizeAreUnconfigured(String formats, String limit) {
    var upload = file("file.pdf", "%PDF-1.7");

    var error = assertThrows(ResponseStatusException.class,
        () -> new UploadPolicy(formats, limit).validate(upload));

    assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
  }

  @Test
  void normalizesFilenameAndAssignsMimeWithoutTrustingClient() {
    var file = new MockMultipartFile("file", "../../manual.pdf", "text/html",
        "%PDF-1.7".getBytes(StandardCharsets.US_ASCII));
    var validated = new UploadPolicy("pdf", "1MB").validate(file);
    assertEquals("manual.pdf", validated.filename());
    assertEquals("application/pdf", validated.contentType());
  }

  @Test
  void rejectsUnsupportedConfiguredFormats() {
    assertThrows(IllegalArgumentException.class, () -> new UploadPolicy("exe", "1MB"));
  }

  @Test
  void acceptsFileAtSizeLimitAndRejectsOneByteOver() {
    UploadPolicy policy = new UploadPolicy("pdf", "8B");
    String pdf = "%PDF-1.7";

    assertArrayEquals(pdf.getBytes(StandardCharsets.US_ASCII),
        policy.validate(file("file.pdf", pdf)).bytes());
    var error = assertThrows(ResponseStatusException.class,
        () -> policy.validate(file("file.pdf", "%PDF-1.70")));
    assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, error.getStatusCode());
  }

  @Test
  void acceptsFilenameAtLengthLimitAndRejectsOneCharacterOver() {
    UploadPolicy policy = new UploadPolicy(" PDF ", "1MB");
    String atLimit = "x".repeat(251) + ".PDF";

    assertEquals(atLimit, policy.validate(file(atLimit, "%PDF-1.7")).filename());
    assertThrows(IllegalArgumentException.class,
        () -> policy.validate(file("x" + atLimit, "%PDF-1.7")));
  }

  @ParameterizedTest
  @CsvSource({"jpg, ffd8ff, image/jpeg", "jpeg, ffd8ff, image/jpeg",
      "png, 89504e470d0a1a0a, image/png", "webm, 1a45dfa3, video/webm",
      "mp4, 0000000c667479706d703432, video/mp4", "webp, 524946463030303057454250, image/webp",
      "docx, 504b0304, application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      "xlsx, 504b0304, application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      "pptx, 504b0304, application/vnd.openxmlformats-officedocument.presentationml.presentation"})
  void acceptsMinimumSignatureAndReturnsExactMime(String extension, String hex, String mime) {
    byte[] bytes = HexFormat.of().parseHex(hex);
    var policy = new UploadPolicy(extension, "1MB");
    var result = policy.validate(upload(extension, bytes));
    assertEquals(mime, result.contentType());
    assertArrayEquals(bytes, result.bytes());
    int[] offsets = switch (extension) {
      case "mp4" -> new int[]{4, 5, 6, 7};
      case "webp" -> new int[]{0, 8, 9, 10, 11};
      default -> new int[]{0};
    };
    for (int offset : offsets) {
      byte[] invalid = bytes.clone();
      invalid[offset] ^= 1;
      assertThrows(IllegalArgumentException.class,
          () -> policy.validate(upload(extension, invalid)),
          () -> extension + " signature byte " + offset);
    }
  }

  @ParameterizedTest
  @CsvSource({"file.pdf, '', Arquivo vazio.",
      "file, 255044462d, Formato de arquivo n\u00e3o permitido.",
      "file.exe, 255044462d, Formato de arquivo n\u00e3o permitido.",
      "file.pdf, 25504446, Conte\u00fado incompat\u00edvel com a extens\u00e3o do arquivo.",
      "file.webp, 5249464630303030574542, Conte\u00fado incompat\u00edvel com a extens\u00e3o do arquivo.",
      "file.webp, 524946463030303057415645, Conte\u00fado incompat\u00edvel com a extens\u00e3o do arquivo.",
      "file.mp4, 0000000c667479706d7034, Conte\u00fado incompat\u00edvel com a extens\u00e3o do arquivo.",
      "file.mp4, 0000000c667479716d703432, Conte\u00fado incompat\u00edvel com a extens\u00e3o do arquivo."})
  void rejectsInvalidUploadPartitions(String filename, String hex, String message) {
    var file = new MockMultipartFile("file", filename, "text/plain", HexFormat.of().parseHex(hex));
    var error = assertThrows(IllegalArgumentException.class,
        () -> new UploadPolicy("pdf,webp,mp4", "1MB").validate(file));
    assertEquals(message, error.getMessage());
  }

  private MockMultipartFile upload(String extension, byte[] bytes) {
    return new MockMultipartFile("file", "file." + extension, "text/plain", bytes);
  }

  private MockMultipartFile file(String filename, String content) {
    return new MockMultipartFile("file", filename, "application/pdf",
        content.getBytes(StandardCharsets.US_ASCII));
  }
}
