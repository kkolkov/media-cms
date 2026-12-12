package com.cms.media;

import com.cms.media.dto.ContentRequest;
import com.cms.media.entity.ContentType;
import com.cms.media.repository.ContentRepository;
import com.cms.media.service.ContentService;
import com.cms.media.service.StatsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
class ContentDeletionTest {
    @Autowired ContentService service;
    @Autowired ContentRepository repository;
    @Autowired CacheManager caches;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean StatsService stats;

    private Long createCachedContent() {
        Long id = service.create(new ContentRequest(ContentType.ARTICLE, "Delete test", "Text", "Author",
                LocalDate.of(2026, 12, 12), null, null, null)).id();
        service.get(id);
        assertNotNull(caches.getCache("content").get(id));
        return id;
    }

    @Test
    void cleansRedisOnlyAfterCommit() {
        Long id = createCachedContent();
        doAnswer(call -> {
            // A separate transaction observes the already committed deletion.
            var read = new TransactionTemplate(transactions);
            read.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            assertFalse(Boolean.TRUE.equals(read.execute(status -> repository.existsById(id))));
            return null;
        }).when(stats).delete(id);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            service.delete(id);
            verifyNoInteractions(stats);
            assertNotNull(caches.getCache("content").get(id));
        });
        verify(stats).delete(id);
        assertNull(caches.getCache("content").get(id));
        assertFalse(repository.existsById(id));
        assertThrows(ResponseStatusException.class, () -> service.delete(id));
        verifyNoMoreInteractions(stats);
    }

    @Test
    void rollbackKeepsContentAndRedisData() {
        Long id = createCachedContent();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            service.delete(id);
            status.setRollbackOnly();
        });
        assertTrue(repository.existsById(id));
        assertNotNull(caches.getCache("content").get(id));
        verifyNoInteractions(stats);
    }
}
