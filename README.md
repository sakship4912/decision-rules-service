# Decision Rules Service

A Java 21/Spring Boot service that approves, reviews or declines a payment using rules stored in PostgreSQL. A rule change goes live in about a second, without releasing the application. A React/TypeScript page lets you edit, test and publish rules.

Practice project with made-up rules.

## Run it
Needs Java 21, Maven, Node.js 22 and Docker.

    docker compose up -d
    (cd web && npm ci && npm run build)
    cd service && mvn spring-boot:run

Open http://localhost:8080. To ask for a decision:

    curl localhost:8080/api/decisions -H 'Content-Type: application/json' \
      -d '{"requestId":"r1","ruleSet":"payments","facts":{"country":"IN","amount":60000,"accountAgeDays":5}}'

## Test it
- `cd web && npm test`: 3 tests
- `cd service && mvn verify`: 29 tests (PostgreSQL must be running)
- `tests/ci.sh`: 25 API and browser tests on the built Docker image, see [tests](tests/README.md)

## Kubernetes
`./run_k8s.sh` builds everything and starts three copies on a local cluster. It also needs `kind` and `kubectl`.
Load test, with [k6](https://k6.io): `k6 run load/decisions.js`

Last result, 30 Dec 2026, one 4-CPU machine: 300 decisions a second for 40 seconds, 12,000 decisions, none failed. New rules were published and one of the three copies was stopped during the run. One machine, so this shows correct behaviour under load, not production speed.

## How it works
See [docs/design.md](docs/design.md). There is no login yet, so do not put it on the internet as it is.
