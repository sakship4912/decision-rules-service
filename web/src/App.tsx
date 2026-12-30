import { useEffect, useState } from 'react'
import { api, type Outcome, type Version } from './api'

const OUTCOMES: Outcome[] = ['APPROVE', 'REVIEW', 'DECLINE']
type Draft = { id: string; outcome: Outcome; reason: string; when: string }
const SAMPLE = '{"country": "IN", "amount": 60000, "accountAgeDays": 5}'

export function App({ ruleSet }: { ruleSet: string }) {
  const [versions, setVersions] = useState<Version[]>([])
  const [fallback, setFallback] = useState<Outcome>('APPROVE')
  const [rules, setRules] = useState<Draft[]>([])
  const [facts, setFacts] = useState(SAMPLE)
  const [message, setMessage] = useState('')

  function edit(version: Version) {
    setFallback(version.definition.defaultOutcome)
    setRules(version.definition.rules.map(r => ({ ...r, when: JSON.stringify(r.when, null, 2) })))
  }

  /** Runs one action and shows its result, or the server's error. */
  async function run(action: () => Promise<string>) {
    try { setMessage(await action()) } catch (e) { setMessage(`Error: ${(e as Error).message}`) }
  }

  async function reload() {
    const loaded = await api.versions(ruleSet)
    setVersions(loaded)
    return loaded
  }

  useEffect(() => {
    run(async () => {
      const loaded = await reload()
      const active = loaded.find(v => v.active)
      if (active) edit(active)
      return ''
    })
  }, [ruleSet])

  const change = (index: number, part: Partial<Draft>) =>
    setRules(rules.map((rule, i) => (i === index ? { ...rule, ...part } : rule)))

  function moveUp(index: number) {
    const next = [...rules]
    ;[next[index - 1], next[index]] = [next[index], next[index - 1]]
    setRules(next)
  }

  const save = () => run(async () => {
    const parsed = rules.map(rule => {
      try { return { ...rule, when: JSON.parse(rule.when) } } catch { throw new Error(`The condition of "${rule.id}" is not valid JSON`) }
    })
    const { version } = await api.save(ruleSet, { defaultOutcome: fallback, rules: parsed })
    await reload()
    return `Saved draft version ${version}. Test it, then publish it.`
  })

  const test = (version: number) => run(async () => {
    const result = await api.test(ruleSet, version, JSON.parse(facts))
    return `Version ${version} answers ${result.outcome}: ${result.reason}`
  })

  const publish = (version: number) => run(async () => {
    await api.publish(ruleSet, version)
    await reload()
    return `Version ${version} is live.`
  })

  return (
    <main>
      <h1>Rules: {ruleSet}</h1>
      <p>Rules run from top to bottom. The first match decides.</p>
      {rules.map((rule, i) => (
        <fieldset key={i}>
          <legend>Rule {i + 1}</legend>
          <label>Name<input value={rule.id} onChange={e => change(i, { id: e.target.value })} /></label>
          <label>Condition<textarea value={rule.when} onChange={e => change(i, { when: e.target.value })} /></label>
          <label>Outcome
            <select value={rule.outcome} onChange={e => change(i, { outcome: e.target.value as Outcome })}>
              {OUTCOMES.map(o => <option key={o}>{o}</option>)}
            </select>
          </label>
          <label>Reason<input value={rule.reason} onChange={e => change(i, { reason: e.target.value })} /></label>
          <div>
            <button disabled={i === 0} onClick={() => moveUp(i)}>Move up</button>
            <button onClick={() => setRules(rules.filter((_, n) => n !== i))}>Remove</button>
          </div>
        </fieldset>
      ))}
      <label>If no rule matches
        <select value={fallback} onChange={e => setFallback(e.target.value as Outcome)}>
          {OUTCOMES.map(o => <option key={o}>{o}</option>)}
        </select>
      </label>
      <p>
        <button onClick={() => setRules([...rules, { id: `rule-${rules.length + 1}`, outcome: 'REVIEW', reason: '', when: '{"field": "amount", "op": "GT", "value": 1000}' }])}>Add rule</button>
        <button className="main" onClick={save}>Save draft</button>
      </p>
      <p role="status">{message}</p>
      <h2>Versions</h2>
      <label>Sample facts for testing<textarea value={facts} onChange={e => setFacts(e.target.value)} /></label>
      <ul>
        {versions.map(v => (
          <li key={v.version}>
            Version {v.version} {v.active && <strong>(live)</strong>}
            <button onClick={() => test(v.version)}>Test version {v.version}</button>
            <button onClick={() => edit(v)}>Edit a copy of version {v.version}</button>
            {!v.active && <button onClick={() => publish(v.version)}>Publish version {v.version}</button>}
          </li>
        ))}
      </ul>
    </main>
  )
}
