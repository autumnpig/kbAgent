package com.kbagent.document;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class DocumentProgressStore {

    private static final Logger log = LoggerFactory.getLogger(DocumentProgressStore.class);
    private static final Duration TTL = Duration.ofHours(24);

    private final StringRedisTemplate redisTemplate;

    public DocumentProgressStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void save(String documentId, DocumentStatus status, int progress, String error) {
        String value = status.name() + "|" + progress + "|" + (error == null ? "" : error);
        try {
            redisTemplate.opsForValue().set(key(documentId), value, TTL);
        } catch (RuntimeException exception) {
            log.warn("Unable to cache document progress for {}", documentId, exception);
        }
    }

    public void delete(String documentId) {
        try {
            redisTemplate.delete(key(documentId));
        } catch (RuntimeException exception) {
            log.warn("Unable to delete cached document progress for {}", documentId, exception);
        }
    }

    private String key(String documentId) {
        return "kbagent:document:progress:" + documentId;
    }
}
