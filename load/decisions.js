// Constant arrival rate. Halfway through, new rules are published while requests keep coming.
import http from 'k6/http'
import { check, sleep } from 'k6'
import { Counter } from 'k6/metrics'

const URL = __ENV.URL || 'http://localhost:8080'
const SECONDS = Number(__ENV.SECONDS || 40)
const JSON_TYPE = { headers: { 'Content-Type': 'application/json' } }
const oldRules = new Counter('decided_by_old_rules')
const newRules = new Counter('decided_by_new_rules')

export const options = {
  scenarios: {
    decisions: { executor: 'constant-arrival-rate', rate: Number(__ENV.RATE || 300), duration: `${SECONDS}s`, preAllocatedVUs: 100, maxVUs: 400 },
    publish: { executor: 'shared-iterations', exec: 'publish', vus: 1, iterations: 1, startTime: `${SECONDS / 2}s` },
  },
  thresholds: { http_req_failed: ['rate==0'], checks: ['rate==1'], dropped_iterations: ['count==0'] },
}

const rules = limit => JSON.stringify({ defaultOutcome: 'APPROVE', rules: [
  { id: 'limit', outcome: 'DECLINE', reason: 'Over limit', when: { field: 'amount', op: 'GT', value: limit } }] })

export function setup() {
  const name = `load-${Date.now()}`
  const base = `${URL}/api/rule-sets/${name}/versions`
  http.post(base, rules(1000), JSON_TYPE)
  http.post(base, rules(500), JSON_TYPE)
  http.post(`${base}/1/publish`, null)
  sleep(3) // Each copy of the service looks for new rules once a second.
  return { name, base }
}

export default function ({ name }) {
  const amount = Math.floor(Math.random() * 1500)
  const requestId = `${name}-${__VU}-${__ITER}`
  const r = http.post(`${URL}/api/decisions`, JSON.stringify({ requestId, ruleSet: name, facts: { amount } }), JSON_TYPE)
  const limit = r.status === 200 && r.json('version') === 1 ? 1000 : 500
  check(r, { 'the answer matches the version that made it': x => x.status === 200 && x.json('outcome') === (amount > limit ? 'DECLINE' : 'APPROVE') })
  if (limit === 1000) oldRules.add(1); else newRules.add(1)
}

export function publish({ base }) { http.post(`${base}/2/publish`, null) }
