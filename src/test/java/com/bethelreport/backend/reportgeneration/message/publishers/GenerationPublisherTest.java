package com.bethelreport.backend.reportgeneration.message.publishers;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.bethelreport.backend.reportgeneration.entities.GenerationFormat;
import com.bethelreport.backend.reportgeneration.entities.GenerationType;
import com.bethelreport.backend.reportgeneration.message.dtos.GenerationMessage;
import java.time.LocalDate;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class GenerationPublisherTest {

  private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
  private final GenerationPublisher generationPublisher = new GenerationPublisher(rabbitTemplate,
      "report.exchange", "report.generate");
  private final GenerationMessage message = new GenerationMessage(1L, 10L,
      GenerationType.FINANCEIRO, GenerationFormat.PDF, LocalDate.of(2026, 1, 1),
      LocalDate.of(2026, 6, 30), "council@example.com");

  @Test
  void publishesOnlyWhenBrokerConfirmsAndRoutesTheMessage() {
    brokerReplies(
        correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(true, "")));
    assertDoesNotThrow(() -> generationPublisher.publish(message));

    brokerReplies(correlation -> correlation.getFuture()
        .complete(new CorrelationData.Confirm(false, "queue full")));
    var nack = assertThrowsExactly(AmqpException.class, () -> generationPublisher.publish(message));
    brokerReplies(correlation -> {
      correlation.setReturned(new ReturnedMessage(new Message(new byte[0], new MessageProperties()),
          312, "NO_ROUTE", "report.exchange", "report.generate"));
      correlation.getFuture().complete(new CorrelationData.Confirm(true, ""));
    });
    var unrouted = assertThrowsExactly(AmqpException.class,
        () -> generationPublisher.publish(message));
    brokerReplies(correlation -> correlation.getFuture()
        .completeExceptionally(new IllegalStateException("channel closed")));
    var failed = assertThrowsExactly(AmqpException.class,
        () -> generationPublisher.publish(message));

    assertAll(() -> assertTrue(nack.getMessage().contains("reason=queue full")),
        () -> assertTrue(unrouted.getMessage().startsWith("Broker could not route")),
        () -> assertTrue(failed.getMessage().startsWith("Confirm failed")));
    verify(rabbitTemplate, times(4)).convertAndSend(eq("report.exchange"), eq("report.generate"),
        eq(message), any(CorrelationData.class));
  }

  private void brokerReplies(Consumer<CorrelationData> reply) {
    doAnswer(invocation -> {
      reply.accept(invocation.getArgument(3));
      return null;
    }).when(rabbitTemplate).convertAndSend(any(String.class), any(String.class),
        any(GenerationMessage.class), any(CorrelationData.class));
  }
}
