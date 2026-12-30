export type Outcome = 'APPROVE' | 'REVIEW' | 'DECLINE'
export type Rule = { id: string; outcome: Outcome; reason: string; when: unknown }
export type Definition = { defaultOutcome: Outcome; rules: Rule[] }
export type Version = { version: number; active: boolean; definition: Definition }
export type Result = { outcome: Outcome; ruleId: string | null; reason: string; version: number }

async function call<T>(path: string, body?: unknown): Promise<T> {
  const response = await fetch(`/api/rule-sets/${path}`, body === undefined ? undefined : {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body),
  })
  const data = await response.json()
  if (!response.ok) throw new Error(data.detail ?? 'The server returned an error')
  return data
}

export const api = {
  versions: (name: string) => call<Version[]>(`${name}/versions`),
  save: (name: string, definition: Definition) => call<{ version: number }>(`${name}/versions`, definition),
  test: (name: string, version: number, facts: unknown) => call<Result>(`${name}/versions/${version}/test`, facts),
  publish: (name: string, version: number) => call<{ active: number }>(`${name}/versions/${version}/publish`, {}),
}
