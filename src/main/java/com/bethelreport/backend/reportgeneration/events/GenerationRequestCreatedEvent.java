package com.bethelreport.backend.reportgeneration.events;

import com.bethelreport.backend.reportgeneration.message.dtos.GenerationMessage;

public record GenerationRequestCreatedEvent(GenerationMessage message) {
}
