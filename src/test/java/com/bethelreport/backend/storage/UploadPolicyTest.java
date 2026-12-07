package com.bethelreport.backend.storage;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class UploadPolicyTest {
  @Test
  void rejectsUnconfiguredOrUnsupportedUploadConfiguration() {
    var upload = file("file.pdf", "%PDF-1.7");
    assertAll(Stream.of(new String[]{"", "1MB"}, new String[]{"pdf", "0B"}).map(config -> () -> {
      var error = assertThrows(ResponseStatusException.class,
          () -> new UploadPolicy(config[0], config[1]).validate(upload), config[0] + config[1]);
      assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
    }));
    assertThrows(IllegalArgumentException.class, () -> new UploadPolicy("exe", "1MB"));
  }

  @Test
  void enforcesTheUploadLimitOnReportedSizeAndReadBytes() {
    UploadPolicy policy = new UploadPolicy("pdf", "8B");
    String pdf = "%PDF-1.7";

    var upload = new MockMultipartFile("file", "../../.pdf", "text/html",
        pdf.getBytes(StandardCharsets.US_ASCII));
    var validated = policy.validate(upload);
    assertEquals(".pdf", validated.filename());
    assertEquals("application/pdf", validated.contentType());
    assertArrayEquals(pdf.getBytes(StandardCharsets.US_ASCII), validated.bytes());
    assertUploadTooLarge(policy, uploadWithReportedSize(pdf, 9));
    assertUploadTooLarge(policy, uploadWithReportedSize(pdf + "0", 8));
  }

  private void assertUploadTooLarge(UploadPolicy policy, MockMultipartFile upload) {
    var error = assertThrows(ResponseStatusException.class, () -> policy.validate(upload));
    assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, error.getStatusCode());
    assertEquals("Arquivo excede o limite permitido.", error.getReason());
  }

  private MockMultipartFile uploadWithReportedSize(String content, long reportedSize) {
    return new MockMultipartFile("file", "file.pdf", "application/pdf",
        content.getBytes(StandardCharsets.US_ASCII)) {
      @Override
      public long getSize() {
        return reportedSize;
      }
    };
  }

  @Test
  void acceptsFilenameAtLengthLimitAndRejectsOneCharacterOver() {
    UploadPolicy policy = new UploadPolicy(" PDF ", "1MB");
    String atLimit = "x".repeat(251) + ".PDF";

    assertEquals(atLimit, policy.validate(file(atLimit, "%PDF-1.7")).filename());
    assertThrows(IllegalArgumentException.class,
        () -> policy.validate(file("x" + atLimit, "%PDF-1.7")));
  }

  @Test
  void acceptsMinimumImageSignaturesAndReturnsExactMime() {
    assertAll(Stream
        .of(new String[]{"jpg", "ffd8ff", "image/jpeg"},
            new String[]{"jpeg", "ffd8ff", "image/jpeg"},
            new String[]{"png", "89504e470d0a1a0a", "image/png"},
            new String[]{"webp", "524946463030303057454250", "image/webp"})
        .map(entry -> () -> assertSignature(entry[0], entry[1], entry[2])));
  }

  @Test
  void acceptsMinimumMediaAndOfficeSignaturesAndReturnsExactMime() {
    assertAll(Stream
        .of(new String[]{"webm", "1a45dfa3", "video/webm"},
            new String[]{"mp4", "0000000c667479706d703432", "video/mp4"},
            new String[]{"docx", "504b0304",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"},
            new String[]{"xlsx", "504b0304",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"},
            new String[]{"pptx", "504b0304",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation"})
        .map(entry -> () -> assertSignature(entry[0], entry[1], entry[2])));
  }

  private void assertSignature(String extension, String hex, String mime) {
    byte[] bytes = HexFormat.of().parseHex(hex);
    var policy = new UploadPolicy(extension, "1MB");
    var result = policy.validate(upload(extension, bytes));
    assertEquals(mime, result.contentType(), extension);
    assertArrayEquals(bytes, result.bytes(), extension);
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

  @Test
  void rejectsEmptyFilesAndFormatsOutsideTheAllowList() {
    String notAllowed = "Formato de arquivo não permitido.";
    assertInvalidUploads(new String[]{"file.pdf", "", "Arquivo vazio."},
        new String[]{"file", "255044462d", notAllowed},
        new String[]{"file.exe", "255044462d", notAllowed});
  }

  @Test
  void rejectsContentWhoseSignatureDoesNotMatchTheExtension() {
    String mismatch = "Conteúdo incompatível com a extensão do arquivo.";
    assertInvalidUploads(new String[]{"file.pdf", "25504446", mismatch},
        new String[]{"file.webp", "5249464630303030574542", mismatch},
        new String[]{"file.webp", "524946463030303057415645", mismatch},
        new String[]{"file.mp4", "0000000c667479706d7034", mismatch},
        new String[]{"file.mp4", "0000000c667479716d703432", mismatch});
  }

  private void assertInvalidUploads(String[]... partitions) {
    assertAll(Stream.of(partitions).map(entry -> () -> {
      var file = new MockMultipartFile("file", entry[0], "text/plain",
          HexFormat.of().parseHex(entry[1]));
      var error = assertThrows(IllegalArgumentException.class,
          () -> new UploadPolicy("pdf,webp,mp4", "1MB").validate(file), entry[0] + entry[1]);
      assertEquals(entry[2], error.getMessage(), entry[0] + " " + entry[1]);
    }));
  }

  private MockMultipartFile upload(String extension, byte[] bytes) {
    return new MockMultipartFile("file", "file." + extension, "text/plain", bytes);
  }

  private MockMultipartFile file(String filename, String content) {
    return new MockMultipartFile("file", filename, "application/pdf",
        content.getBytes(StandardCharsets.US_ASCII));
  }
}
