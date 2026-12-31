package com.careerradar.infrastructure.adapter.out.cache;

import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.port.out.JobPostingRepository;
import com.careerradar.infrastructure.config.DeduplicationProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisDeduplicationAdapterTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private JobPostingRepository jobPostingRepository;

    private RedisDeduplicationAdapter adapter;
    private JobFingerprint fingerprint;

    @BeforeEach
    void setUp() {
        DeduplicationProperties properties = new DeduplicationProperties("careerradar:job:fingerprint:", Duration.ofDays(30));
        adapter = new RedisDeduplicationAdapter(redisTemplate, jobPostingRepository, properties);
        fingerprint = JobFingerprint.generate("github-issues-br", "Acme", "Java Dev", "42");
    }

    @Test
    void shouldReturnTrueImmediatelyOnRedisHitWithoutQueryingDatabase() {
        String key = "careerradar:job:fingerprint:" + fingerprint.value();
        when(redisTemplate.hasKey(key)).thenReturn(true);

        boolean seen = adapter.isAlreadySeen(fingerprint);

        assertThat(seen).isTrue();
        verify(jobPostingRepository, never()).existsByFingerprint(fingerprint);
    }

    @Test
    void shouldFallbackToDatabaseWhenRedisMissesOrFails() {
        String key = "careerradar:job:fingerprint:" + fingerprint.value();
        when(redisTemplate.hasKey(key)).thenThrow(new RedisConnectionFailureException("Redis down"));
        when(jobPostingRepository.existsByFingerprint(fingerprint)).thenReturn(true);

        boolean seen = adapter.isAlreadySeen(fingerprint);

        assertThat(seen).isTrue();
        verify(jobPostingRepository).existsByFingerprint(fingerprint);
    }

    @Test
    void shouldMarkAsSeenWith30DayTtl() {
        String key = "careerradar:job:fingerprint:" + fingerprint.value();
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        adapter.markAsSeen(fingerprint);

        verify(valueOperations).set(key, "1", Duration.ofDays(30));
    }
}
