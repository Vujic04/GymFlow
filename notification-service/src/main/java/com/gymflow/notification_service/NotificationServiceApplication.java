package com.gymflow.notification_service;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class NotificationServiceApplication {

	@Value("${gymflow.rabbitmq.exchange}")
	private String exchangeName;

	@Value("${gymflow.rabbitmq.queue}")
	private String queueName;

	@Value("${gymflow.rabbitmq.routing-key}")
	private String routingKey;

	public static void main(String[] args) {
		SpringApplication.run(NotificationServiceApplication.class, args);
	}

	// Exchange na koji booking-service salje poruke o rezervacijama
	@Bean
	public TopicExchange bookingExchange() {
		return new TopicExchange(exchangeName);
	}

	// Red iz kog notification-service cita poruke (durable: prezivljava restart RabbitMQ-a)
	@Bean
	public Queue notificationQueue() {
		return new Queue(queueName, true);
	}

	// Veza: sve poruke ciji routing key pocinje sa "booking." (booking.#) idu u notificationQueue
	@Bean
	public Binding notificationBinding(Queue notificationQueue, TopicExchange bookingExchange) {
		return BindingBuilder.bind(notificationQueue).to(bookingExchange).with(routingKey);
	}

	// Poruke se salju i primaju kao JSON
	@Bean
	public MessageConverter jsonMessageConverter() {
		return new Jackson2JsonMessageConverter();
	}

}
