package com.cms.media.service;

import com.cms.media.dto.ContentRequest;
import com.cms.media.dto.ContentResponse;
import com.cms.media.entity.Content;
import com.cms.media.entity.ContentType;
import com.cms.media.repository.ContentRepository;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

@Service
public class ContentService {
    private final ContentRepository repository;

    private final ApplicationEventPublisher events;

    public ContentService(ContentRepository repository, ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
    }

    public List<ContentResponse> getAll() {
        return repository.findAll().stream().map(ContentResponse::from).toList();
    }

    @Cacheable(value = "content", key = "#id")
    public ContentResponse get(Long id) {
        return ContentResponse.from(findEntity(id));
    }

    private Content findEntity(Long id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Content not found"));
    }

    public ContentResponse create(ContentRequest request) {
        return ContentResponse.from(repository.save(fill(new Content(), request)));
    }

    @CacheEvict(value = "content", key = "#id")
    public ContentResponse update(Long id, ContentRequest request) {
        return ContentResponse.from(repository.save(fill(findEntity(id), request)));
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(findEntity(id));
        events.publishEvent(new ContentDeleted(id));
    }

    private Content fill(Content content, ContentRequest request) {
        if (request.type() == ContentType.ARTICLE) {
            if (blank(request.text()) || blank(request.author()) || request.publicationDate() == null) {
                throw badRequest("Article needs text, author and publication date");
            }
        } else {
            if (!validUrl(request.url())) {
                throw badRequest("Video and podcast need an HTTP or HTTPS URL");
            }
            if (request.type() == ContentType.VIDEO && (request.duration() == null || request.duration() <= 0)) {
                throw badRequest("Video needs a positive duration in seconds");
            }
            if (request.type() == ContentType.PODCAST && (request.episodes() == null || request.episodes().isEmpty())) {
                throw badRequest("Podcast needs episodes");
            }
        }
        content.setType(request.type());
        content.setTitle(request.title());
        content.setText(request.type() == ContentType.ARTICLE ? request.text() : null);
        content.setAuthor(request.type() == ContentType.ARTICLE ? request.author() : null);
        content.setPublicationDate(request.type() == ContentType.ARTICLE ? request.publicationDate() : null);
        content.setUrl(request.type() == ContentType.ARTICLE ? null : request.url());
        content.setDuration(request.type() == ContentType.VIDEO ? request.duration() : null);
        content.setEpisodes(request.type() == ContentType.PODCAST ? new ArrayList<>(request.episodes()) : new ArrayList<>());
        return content;
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private boolean validUrl(String value) {
        if (blank(value)) {
            return false;
        }
        try {
            URI uri = URI.create(value);
            return ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) && uri.getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
