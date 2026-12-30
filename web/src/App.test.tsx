import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'

const definition = {
  defaultOutcome: 'APPROVE',
  rules: ['first', 'second'].map(id => ({ id, outcome: 'DECLINE', reason: 'r', when: { field: 'amount', op: 'GT', value: 5 } })),
}
const fetchMock = vi.fn()

function reply(body: unknown, ok = true) {
  fetchMock.mockResolvedValueOnce({ ok, json: async () => body })
}

beforeEach(async () => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  reply([{ version: 2, active: false, definition }, { version: 1, active: true, definition }])
  render(<App ruleSet="payments" />)
  await screen.findByText('(live)')
})
afterEach(cleanup)

test('saves the rules in the order shown', async () => {
  fireEvent.click(screen.getAllByText('Move up')[1])
  reply({ version: 3 })
  reply([])
  fireEvent.click(screen.getByText('Save draft'))
  await screen.findByText(/Saved draft version 3/)
  const sent = JSON.parse(fetchMock.mock.calls[1][1].body)
  expect(sent.rules.map((r: { id: string }) => r.id)).toEqual(['second', 'first'])
})

test('does not send a condition that is not valid JSON', async () => {
  fireEvent.change(screen.getAllByLabelText('Condition')[0], { target: { value: '{oops' } })
  fireEvent.click(screen.getByText('Save draft'))
  await screen.findByText(/"first" is not valid JSON/)
  expect(fetchMock).toHaveBeenCalledTimes(1)
})

test('shows the server error when publishing fails', async () => {
  reply({ detail: 'No version 2 of payments' }, false)
  fireEvent.click(screen.getByText('Publish version 2'))
  await screen.findByText('Error: No version 2 of payments')
})
