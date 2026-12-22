package com.paytrace.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paytrace.tx.Types;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.*;
import org.springframework.util.backoff.FixedBackOff;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class PaymentEvents {
    public record Confirmation(String eventId, Long transactionId, Types.Source source, Types.SourceStatus status) {}
    static final String TOPIC = "payment-confirmations";

    private final KafkaTemplate<String, String> kafka;
    private final ConfirmationHandler handler;
    private final ObjectMapper json;

    public PaymentEvents(KafkaTemplate<String, String> kafka, ConfirmationHandler handler, ObjectMapper json) {
        this.kafka = kafka;
        this.handler = handler;
        this.json = json;
    }

    @PostMapping("/api/events/confirmations")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void publish(@RequestBody Confirmation c) {
        if (c.eventId() == null || c.eventId().isBlank() || c.eventId().length() > 64 || c.transactionId() == null
                || c.source() == null || c.status() == null || c.status() == Types.SourceStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid event");
        }
        try {
            kafka.send(TOPIC, c.transactionId().toString(), json.writeValueAsString(c)).get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Kafka unavailable. Try again.");
        }
    }

    @KafkaListener(topics = TOPIC)
    void consume(String message) throws Exception {
        handler.apply(json.readValue(message, Confirmation.class));
    }

    @Bean NewTopic confirmations() { return new NewTopic(TOPIC, 1, (short) 1); }

    @Bean NewTopic deadLetters() { return new NewTopic(TOPIC + ".DLT", 1, (short) 1); }

    /** Two retries, then the message goes to the dead-letter topic. */
    @Bean
    DefaultErrorHandler errorHandler(KafkaTemplate<String, String> template) {
        var recoverer = new DeadLetterPublishingRecoverer(template,
                (record, error) -> new TopicPartition(TOPIC + ".DLT", 0));
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000, 2));
    }
}
