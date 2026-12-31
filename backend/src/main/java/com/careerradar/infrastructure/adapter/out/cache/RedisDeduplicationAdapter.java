package com.careerradar.infrastructure.adapter.out.cache;

import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.port.out.JobDeduplicationPort;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.infrastructure.config.DeduplicationProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis-backed deduplication adapter using a 30-day TTL per JobFingerprint,
 * with automatic fallback to PostgreSQL UNIQUE(fingerprint) lookup when Redis is unavailable.
 */
@Component
public class RedisDeduplicationAdapter implements JobDeduplicationPort {

    private static final Logger log = LoggerFactory.getLogger(RedisDeduplicationAdapter.class);

    private final StringRedisTemplate redisTemplate;
    private final JobPostingRepository jobPostingRepository;
    private final DeduplicationProperties properties;

    public RedisDeduplicationAdapter(
            StringRedisTemplate redisTemplate,
            JobPostingRepository jobPostingRepository,
            DeduplicationProperties properties
    ) {
        this.redisTemplate = redisTemplate;
        this.jobPostingRepository = jobPostingRepository;
        this.properties = properties;
    }

    @Override
    public boolean isAlreadySeen(JobFingerprint fingerprint) {
        String key = buildKey(fingerprint);
        try {
            Boolean exists = redisTemplate.hasKey(key);
            if (Boolean.TRUE.equals(exists)) {
                return true;
            }
        } catch (DataAccessException ex) {
            log.warn("Redis unavailable during deduplication lookup for {}: {}. Falling back to database.",
                    fingerprint.value(), ex.getMessage());
        }
        return jobPostingRepository.existsByFingerprint(fingerprint);
    }

    @Override
    public void markAsSeen(JobFingerprint fingerprint) {
        String key = buildKey(fingerprint);
        try {
            redisTemplate.opsForValue().set(key, "1", properties.ttl());
        } catch (DataAccessException ex) {
            log.warn("Redis unavailable while marking fingerprint {} as seen: {}. DB UNIQUE constraint remains active.",
                    fingerprint.value(), ex.getMessage());
        }
    }

    String buildKey(JobFingerprint fingerprint) {
        return properties.keyPrefix() + fingerprint.value();
    }
}
