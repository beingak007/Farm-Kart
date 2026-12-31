package com.farmkart.admin.service;

import com.farmkart.admin.repository.ProcessedDomainEventRepository;
import com.farmkart.admin.repository.entity.ProcessedDomainEvent;
import com.farmkart.starter.common.events.ProcessedEventStore;
import org.springframework.stereotype.Component;

/**
 * Admin-owned storage for the shared {@code DurableEventGuard}:
 * processed event ids live in the admin {@code processed_domain_events} table.
 */
@Component
public class JpaProcessedEventStore implements ProcessedEventStore {

    private final ProcessedDomainEventRepository processedRepo;

    public JpaProcessedEventStore(ProcessedDomainEventRepository processedRepo) {
        this.processedRepo = processedRepo;
    }

    @Override
    public boolean alreadyProcessed(String eventId) {
        return processedRepo.existsById(eventId);
    }

    @Override
    public void markProcessed(String eventId, String topic) {
        processedRepo.save(new ProcessedDomainEvent(eventId, topic));
    }
}
