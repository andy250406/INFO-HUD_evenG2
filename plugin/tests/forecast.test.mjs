import assert from 'node:assert/strict'
import test from 'node:test'
import { forecastRows, hourMs, parseForecast, sampleForecast } from '../src/forecast.ts'

const start = new Date(2026, 0, 1, 23)
const now = start.getTime() + 1000
const hours = sampleForecast(start)

test('hourly rows remain in local chronological order across midnight', () => {
  const rows = forecastRows(parseForecast([...hours].reverse(), now), now, '현재')
  assert.deepEqual(rows.map(row => row.time), ['현재', '00:00', '01:00', '02:00', '03:00', '04:00'])
  assert.equal(rows[2].amount, '2.5 mm')
  assert.equal(rows[2].chance, '80%')
  assert.equal(forecastRows(hours, hours[0].validUntil, '현재').length, 5)
  assert.deepEqual(forecastRows(hours, now + 6 * hourMs, '현재'), [])
})

test('missing and invalid rain readings are distinct from zero', () => {
  const values = [
    { ...hours[0], probability: 0, precipitation: 0 },
    { ...hours[1], probability: null, precipitation: null },
    { ...hours[2], probability: 101, precipitation: -1 },
    { ...hours[3], validUntil: now },
    { ...hours[4], temperature: null },
  ]
  const rows = forecastRows(parseForecast(values, now), now, 'Now')
  assert.deepEqual(rows.map(row => [row.chance, row.amount]), [['0%', '0.0 mm'], ['—', '—'], ['—', '—']])
  assert.deepEqual(parseForecast(undefined, now), [])
})
