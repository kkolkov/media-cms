package com.cms.media.service;

import com.cms.media.dto.ContentRequest;
import com.cms.media.entity.Content;
import com.cms.media.entity.ContentType;
import com.cms.media.repository.ContentRepository;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContentServiceTest {
    ContentRepository repository = mock(ContentRepository.class);
    ContentService service = new ContentService(repository, mock(org.springframework.context.ApplicationEventPublisher.class));

    @Test
    void createsArticleAndRejectsIncompleteArticle() {
        when(repository.save(any(Content.class))).thenAnswer(call -> call.getArgument(0));
        ContentRequest request = new ContentRequest(ContentType.ARTICLE, "Java", "Text", "Ivan",
                LocalDate.of(2026, 11, 24), null, null, null);
        var result = service.create(request);
        assertEquals("Java", result.title());
        assertEquals("Ivan", result.author());
        assertEquals(ContentType.ARTICLE, result.type());
        assertThrows(ResponseStatusException.class, () -> service.create(new ContentRequest(
                ContentType.ARTICLE, "Java", null, "Ivan", LocalDate.now(), null, null, null)));
        verify(repository, times(1)).save(any());
    }

    @Test
    void changingTypeClearsOldFields() {
        Content content = new Content();
        content.setId(1L);
        content.setType(ContentType.PODCAST);
        content.setUrl("https://example.com/audio");
        content.setEpisodes(List.of("First"));
        when(repository.findById(1L)).thenReturn(Optional.of(content));
        when(repository.save(content)).thenReturn(content);
        service.update(1L, new ContentRequest(ContentType.ARTICLE, "Java", "Text", "Ivan",
                LocalDate.now(), null, null, null));
        assertNull(content.getUrl());
        assertTrue(content.getEpisodes().isEmpty());
        assertEquals("Text", content.getText());
        service.delete(1L);
        verify(repository).delete(content);
    }

    @Test
    void missingContentIsNotSavedOrDeleted() {
        assertThrows(ResponseStatusException.class, () -> service.get(50L));
        assertThrows(ResponseStatusException.class, () -> service.delete(50L));
        verify(repository, never()).delete(any());
        verify(repository, never()).save(any());
    }
}
