package com.rulesengine;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final DecisionService decisions;
    private final RuleRepository repository;
    private final RuleCompiler compiler;
    private final RuleCache cache;

    public ApiController(DecisionService decisions, RuleRepository repository, RuleCompiler compiler, RuleCache cache) {
        this.decisions = decisions;
        this.repository = repository;
        this.compiler = compiler;
        this.cache = cache;
    }

    public record DecisionRequest(String requestId, String ruleSet, Map<String, Object> facts) {}

    @PostMapping("/decisions")
    public RuleSet.Result decide(@RequestBody DecisionRequest request) {
        if (request.requestId() == null || request.requestId().isBlank() || request.ruleSet() == null || request.facts() == null)
            throw new InvalidFactsException("requestId, ruleSet and facts are required");
        return decisions.decide(request.requestId(), request.ruleSet(), request.facts());
    }

    @GetMapping("/rule-sets/{name}/versions")
    public List<RuleRepository.Version> versions(@PathVariable String name) { return repository.versions(name); }

    /** Saves a draft. It has no effect on decisions until it is published. */
    @PostMapping("/rule-sets/{name}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Integer> save(@PathVariable String name, @RequestBody JsonNode definition) {
        compiler.compile(0, definition);
        return Map.of("version", repository.save(name, definition));
    }

    /** Tries a saved version on sample facts. Nothing is stored. */
    @PostMapping("/rule-sets/{name}/versions/{version}/test")
    public RuleSet.Result test(@PathVariable String name, @PathVariable int version, @RequestBody Map<String, Object> facts) {
        return load(name, version).evaluate(facts);
    }

    /** Publishing an older version is how you roll back. */
    @PostMapping("/rule-sets/{name}/versions/{version}/publish")
    public Map<String, Integer> publish(@PathVariable String name, @PathVariable int version) {
        load(name, version);
        repository.activate(name, version);
        cache.refresh();
        return Map.of("active", version);
    }

    private RuleSet load(String name, int version) {
        return compiler.compile(version, repository.definition(name, version)
                .orElseThrow(() -> new DecisionService.NotFoundException("No version " + version + " of " + name)));
    }

    @ExceptionHandler({InvalidFactsException.class, InvalidRuleException.class})
    ProblemDetail badRequest(RuntimeException e) { return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage()); }

    @ExceptionHandler(DecisionService.NotFoundException.class)
    ProblemDetail notFound(RuntimeException e) { return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage()); }

    @ExceptionHandler(DecisionService.RequestIdReusedException.class)
    ProblemDetail conflict(RuntimeException e) { return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage()); }
}
