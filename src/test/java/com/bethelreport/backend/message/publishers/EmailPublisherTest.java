package com.bethelreport.backend.message.publishers;

import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.bethelreport.backend.message.dtos.EmailMessage;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class EmailPublisherTest {

  private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
  private final EmailPublisher emailPublisher = new EmailPublisher(rabbitTemplate, "email.exchange",
      "email.invitation");

  @Test
  void allowsRetryAfterBrokerRejectsInvitationEmail() {
    EmailMessage message = new EmailMessage("invited@example.com", "Invitation", "text",
        "<p>invite</p>");
    doAnswer(invocation -> confirm(invocation.getArgument(3), false, "unavailable"))
        .doAnswer(invocation -> confirm(invocation.getArgument(3), true, "")).when(rabbitTemplate)
        .convertAndSend(any(String.class), any(String.class), any(EmailMessage.class),
            any(CorrelationData.class));

    var error = assertThrowsExactly(AmqpException.class, () -> emailPublisher.publish(message));
    assertTrue(error.getMessage().startsWith("Broker NACK: id="));
    assertTrue(error.getMessage().endsWith(", reason=unavailable"));

    emailPublisher.publish(message);

    verify(rabbitTemplate, times(2)).convertAndSend(eq("email.exchange"), eq("email.invitation"),
        eq(message), any(CorrelationData.class));
  }

  private Object confirm(CorrelationData correlation, boolean accepted, String reason) {
    correlation.getFuture().complete(new CorrelationData.Confirm(accepted, reason));
    return null;
  }
}
