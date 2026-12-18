package com.gymflow.booking_service;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

@SpringBootApplication
public class BookingServiceApplication {

	@Value("${gymflow.rabbitmq.exchange}")
	private String exchangeName;

	public static void main(String[] args) {
		SpringApplication.run(BookingServiceApplication.class, args);
	}

	// RestTemplate se pravi preko Spring-ovog builder-a da bi u zahteve dodavao trace zaglavlje.
	// Builder ne postoji u @DataJpaTest testovima (podize se samo baza), pa se tada pravi obican.
	@Bean
	public RestTemplate restTemplate(ObjectProvider<RestTemplateBuilder> builder) {
		return builder.getIfAvailable(RestTemplateBuilder::new).build();
	}

	// Exchange na koji se salju poruke o rezervacijama (isti exchange slusa notification-service)
	@Bean
	public TopicExchange bookingExchange() {
		return new TopicExchange(exchangeName);
	}

	// Poruke se salju kao JSON
	@Bean
	public MessageConverter jsonMessageConverter() {
		return new Jackson2JsonMessageConverter();
	}

}
