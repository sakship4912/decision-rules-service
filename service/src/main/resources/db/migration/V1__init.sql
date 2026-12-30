-- A version never changes after it is saved. Publishing only moves the pointer in active_version.
CREATE TABLE rule_version (
    rule_set   TEXT        NOT NULL,
    version    INT         NOT NULL,
    definition JSONB       NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (rule_set, version)
);

CREATE TABLE active_version (
    rule_set     TEXT PRIMARY KEY,
    version      INT         NOT NULL,
    published_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (rule_set, version) REFERENCES rule_version (rule_set, version)
);

-- The primary key makes a repeated request return the first answer instead of deciding again.
CREATE TABLE decision (
    request_id TEXT PRIMARY KEY,
    rule_set   TEXT        NOT NULL,
    version    INT         NOT NULL,
    facts      JSONB       NOT NULL,
    outcome    TEXT        NOT NULL,
    rule_id    TEXT,
    reason     TEXT        NOT NULL,
    decided_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX decision_by_version ON decision (rule_set, version, outcome);

INSERT INTO rule_version (rule_set, version, definition) VALUES ('payments', 1, '{
  "defaultOutcome": "APPROVE",
  "rules": [
    {"id": "blocked-country", "outcome": "DECLINE", "reason": "Country is blocked",
     "when": {"field": "country", "op": "IN", "value": ["XX", "YY"]}},
    {"id": "large-new-account", "outcome": "REVIEW", "reason": "Large payment from a new account",
     "when": {"all": [{"field": "amount", "op": "GT", "value": 50000},
                      {"field": "accountAgeDays", "op": "LT", "value": 30}]}}
  ]
}');
INSERT INTO active_version (rule_set, version) VALUES ('payments', 1);
