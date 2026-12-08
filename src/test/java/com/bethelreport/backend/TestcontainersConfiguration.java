package com.bethelreport.backend;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

  @Bean
  @ServiceConnection
  PostgreSQLContainer postgresContainer() {
    return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
  }

  @Bean
  @ServiceConnection
  RabbitMQContainer rabbitContainer() {
    return new RabbitMQContainer(DockerImageName.parse("rabbitmq:latest"));
  }

  // Test fixture mirrors the report topology provisioned by message-broker in production.
  @Bean
  DirectExchange reportExchange() {
    return new DirectExchange("report.exchange");
  }

  @Bean
  DirectExchange reportDeadLetterExchange() {
    return new DirectExchange("report.dlx.exchange");
  }

  @Bean
  Queue reportQueue() {
    return QueueBuilder.durable("report.queue").deadLetterExchange("report.dlx.exchange")
        .deadLetterRoutingKey("report.dlq").build();
  }

  @Bean
  Queue reportResultQueue() {
    return QueueBuilder.durable("report.result.queue").build();
  }

  @Bean
  Queue reportDeadLetterQueue() {
    return QueueBuilder.durable("report.dlq").build();
  }

  @Bean
  Binding reportBinding(Queue reportQueue, DirectExchange reportExchange) {
    return BindingBuilder.bind(reportQueue).to(reportExchange).with("report.generate");
  }

  @Bean
  Binding reportResultBinding(Queue reportResultQueue, DirectExchange reportExchange) {
    return BindingBuilder.bind(reportResultQueue).to(reportExchange).with("report.result");
  }

  @Bean
  Binding reportDeadLetterBinding(Queue reportDeadLetterQueue,
      DirectExchange reportDeadLetterExchange) {
    return BindingBuilder.bind(reportDeadLetterQueue).to(reportDeadLetterExchange)
        .with("report.dlq");
  }

}
