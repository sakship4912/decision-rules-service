# Design

**A decision**
1. The rules are already compiled in memory, so no rule lookup is needed.
2. Rules run in order. The first match gives the outcome, the rule name and the reason.
3. The decision is saved with the rule version that made it, then returned.

**Choices**

| Choice | Why | Cost |
|---|---|---|
| Rules are data, not code | Change a rule without a release | Only the supported operators work |
| Versions never change; publishing moves a pointer | Rollback is publishing an older version; every decision can be explained later | Old versions stay in the table |
| Each copy checks for new rules once a second | Simple, no extra system | For up to a second, copies can use different versions |
| The whole rule map is swapped at once | A request never sees half-old, half-new rules | Two versions in memory for a moment |
| `requestId` is the primary key | A retry gets the first answer instead of a second decision | One database write for every decision |
| A missing field is an error | A mistake must not approve a payment | The caller must send every field the rules reach |
| `BigDecimal` for numbers | 0.1 + 0.2 must be 0.3 for money | Slower than `double` |
| If the database is down, keep the last good rules | Rules stay loaded | Decisions still fail, because they cannot be saved |

**A bug the load test found**
Stopping a copy during the first load test lost 2 of 12,000 requests with a dropped connection. The copy had stopped getting new connections, but clients still held open ones. Now it creates a drain file 5 seconds before it stops, and `DrainFilter` tells clients to close their connections. Later runs lost none.
In the same run, another 81 requests failed because the test used a new rule set before every copy had loaded it. The test now waits 3 seconds first. The one-second delay is still there by design.

**What to do next for real traffic**
- Send decisions to Kafka and save them in batches, so the database write is not the limit.
- Split the decision table by date.
- Add login, roles and a second person's approval before publishing.
- Use a managed PostgreSQL with a standby.
