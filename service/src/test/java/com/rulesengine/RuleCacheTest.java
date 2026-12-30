package com.rulesengine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RuleCacheTest {
    private final RuleRepository repository = mock(RuleRepository.class);
    private final RuleCache cache = new RuleCache(repository, new RuleCompiler());

    private void publish(int version) throws Exception {
        JsonNode definition = new ObjectMapper().readTree("{\"defaultOutcome\":\"APPROVE\",\"rules\":[]}");
        when(repository.activeVersions()).thenReturn(Map.of("payments", version));
        when(repository.definition("payments", version)).thenReturn(Optional.of(definition));
    }

    @Test
    void compilesAVersionOnlyOnce() throws Exception {
        publish(1);
        cache.poll();
        cache.poll();
        verify(repository, times(1)).definition("payments", 1);
        publish(2);
        cache.poll();
        assertThat(cache.get("payments").orElseThrow().version()).isEqualTo(2);
    }

    @Test
    void keepsTheLastGoodRulesWhenTheDatabaseIsDown() throws Exception {
        publish(1);
        cache.poll();
        when(repository.activeVersions()).thenThrow(new IllegalStateException("database down"));
        cache.poll();
        assertThat(cache.get("payments").orElseThrow().version()).isEqualTo(1);
    }
}
