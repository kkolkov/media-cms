package com.cms.media.service;

public class StatisticsUnavailableException extends RuntimeException {
    public StatisticsUnavailableException(Throwable cause) {
        super("Statistics are temporarily unavailable", cause);
    }
}
