package com.cms.media.dto;

import com.cms.media.entity.Content;
import com.cms.media.entity.ContentType;
import java.time.LocalDate;
import java.util.List;

public record ContentResponse(Long id, ContentType type, String title, String text,
                              String author, LocalDate publicationDate, String url,
                              Integer duration, List<String> episodes) {
    public ContentResponse {
        episodes = List.copyOf(episodes);
    }

    public static ContentResponse from(Content content) {
        return new ContentResponse(content.getId(), content.getType(), content.getTitle(),
                content.getText(), content.getAuthor(), content.getPublicationDate(),
                content.getUrl(), content.getDuration(), content.getEpisodes());
    }
}
