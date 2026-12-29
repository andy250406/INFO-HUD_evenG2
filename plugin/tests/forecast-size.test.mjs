import assert from 'node:assert/strict'
import test from 'node:test'
import { parseSizes, defaultSizes, sizeOptions } from '../src/display-settings.ts'
import { paintForecast } from '../src/hud.ts'
import { forecastRows, sampleForecast } from '../src/forecast.ts'

test('existing sizes survive migration and forecast text defaults to normal', () => {
  const sizes = parseSizes('{"weatherIcon":0,"temperature":3}')
  assert.deepEqual(sizes, { ...defaultSizes, weatherIcon: 0, temperature: 3 })
  assert.equal(sizes.forecastText, 2)
  assert.equal(parseSizes('{"forecastText":4}').forecastText, 2)
})

test('all four forecast text sizes apply to every row without resizing the icons', () => {
  const now = new Date(2026, 0, 1, 18)
  const rows = forecastRows(sampleForecast(now), now.getTime(), '현재')
  const fontSizes = [12, 14, 16, 19]
  for (const index of sizeOptions.keys()) {
    const { forecastText } = parseSizes(JSON.stringify({ forecastText: index }))
    const labels = []
    const icons = []
    const ctx = new Proxy({
      canvas: { width: 288, height: 144 },
      fillText(label, x, y) { labels.push({ label, y, font: this.font }) },
      scale(x) { icons.push(x) },
    }, { get: (target, key) => target[key] ?? (() => {}) })
    paintForecast(ctx, rows, 'Missing', forecastText)
    assert.equal(labels.length, 24)
    assert.equal(new Set(labels.map(label => label.y)).size, 6)
    assert.ok(labels.every(label => label.font === '600 ' + fontSizes[index] + 'px sans-serif'))
    assert.deepEqual(icons, Array(6).fill(21 / 32))
  }
})
