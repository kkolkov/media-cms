package com.cms.media.service;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ContentDeletionCleanup {
    private final StatsService stats;

    public ContentDeletionCleanup(StatsService stats) {
        this.stats = stats;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @CacheEvict(value = "content", key = "#event.id()")
    public void afterDelete(ContentDeleted event) {
        stats.delete(event.id());
    }
}
