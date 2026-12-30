package com.rulesengine;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Compiled rules in memory, so a decision never waits for a rule lookup.
 * Every copy of the service checks for a new version once a second and swaps the whole map at once:
 * a request sees either the old rules or the new rules, never a mixture.
 */
@Component
public class RuleCache {
    private static final Logger log = LoggerFactory.getLogger(RuleCache.class);
    private final RuleRepository repository;
    private final RuleCompiler compiler;
    private volatile Map<String, RuleSet> active = Map.of();

    public RuleCache(RuleRepository repository, RuleCompiler compiler) {
        this.repository = repository;
        this.compiler = compiler;
    }

    @PostConstruct
    void load() { refresh(); }

    @Scheduled(fixedDelayString = "${rules.refresh-ms}", initialDelayString = "${rules.refresh-ms}")
    void poll() {
        try {
            refresh();
        } catch (RuntimeException e) {
            log.warn("Could not refresh rules; still using the last good version", e);
        }
    }

    synchronized void refresh() {
        Map<String, RuleSet> next = new HashMap<>();
        repository.activeVersions().forEach((name, version) -> {
            RuleSet current = active.get(name);
            next.put(name, current != null && current.version() == version ? current
                    : compiler.compile(version, repository.definition(name, version).orElseThrow()));
        });
        active = Map.copyOf(next);
    }

    public Optional<RuleSet> get(String name) { return Optional.ofNullable(active.get(name)); }
}
