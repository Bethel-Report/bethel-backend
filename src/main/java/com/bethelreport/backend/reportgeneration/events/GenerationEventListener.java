package com.bethelreport.backend.reportgeneration.events;

import com.bethelreport.backend.reportgeneration.message.publishers.GenerationPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class GenerationEventListener {

  private final GenerationPublisher publisher;

  public GenerationEventListener(GenerationPublisher publisher) {
    this.publisher = publisher;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onGenerationRequestCreated(GenerationRequestCreatedEvent event) {
    publisher.publish(event.message());
  }
}
