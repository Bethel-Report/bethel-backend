package email;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class EmailMessageTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void preservesRenderedHtmlAndNullTextInBrokerPayload() throws IOException {
        String html = "<a href=\"https://example.test/action?token=a&b=c\">Continue</a>";
        var message = new RabbitEmailSenderProvider.EmailMessage(
                "person@example.com", "Welcome", null, html);

        JsonNode payload = mapper.readTree(message.toJson());

        assertEquals(4, payload.size());
        assertEquals("person@example.com", payload.path("recipientEmail").textValue());
        assertEquals("Welcome", payload.path("subject").textValue());
        assertTrue(payload.path("textBody").isNull());
        assertEquals(html, payload.path("htmlBody").textValue());
    }

    @Test
    void roundTripsJsonControlCharactersAndNullHtml() throws IOException {
        String subject = "Line\nBreak\t\"quoted\"";
        String text = "Path\\name\r\f\b" + (char) 1;
        var message = new RabbitEmailSenderProvider.EmailMessage(
                "person@example.com", subject, text, null);

        JsonNode payload = mapper.readTree(message.toJson());

        assertEquals(subject, payload.path("subject").textValue());
        assertEquals(text, payload.path("textBody").textValue());
        assertTrue(payload.path("htmlBody").isNull());
    }
}
