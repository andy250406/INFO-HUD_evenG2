export const hourMs = 3_600_000
export type ForecastHour = {
  validUntil: number
  code: number
  temperature: number
  probability?: number
  precipitation?: number
}

export function parseForecast(raw: unknown, now: number): ForecastHour[] {
  if (!Array.isArray(raw)) return []
  const hours = new Map<number, ForecastHour>()
  for (const row of raw) {
    if (!row || !Number.isSafeInteger(row.validUntil) || row.validUntil <= now ||
        row.validUntil > now + 6 * hourMs || !Number.isFinite(row.temperature) ||
        !Number.isInteger(row.code) || row.code < 0 || row.code > 99) continue
    const { validUntil, temperature, code, probability, precipitation } = row
    hours.set(validUntil, {
      validUntil, temperature, code,
      probability: Number.isFinite(probability) && probability >= 0 && probability <= 100 ? probability : undefined,
      precipitation: Number.isFinite(precipitation) && precipitation >= 0 ? precipitation : undefined,
    })
  }
  return [...hours.values()].sort((a, b) => a.validUntil - b.validUntil).slice(0, 6)
}

export function sampleForecast(now: Date): ForecastHour[] {
  const start = new Date(now)
  start.setMinutes(0, 0, 0)
  return [
    [2, 21, 10, 0], [3, 20, 30, 0], [61, 18, 80, 2.5],
    [63, 17, 90, 4.1], [51, 18, 55, 0.4], [1, 19, 15, 0],
  ].map(([code, temperature, probability, precipitation], index) => ({
    validUntil: start.getTime() + (index + 1) * hourMs, code, temperature, probability, precipitation,
  }))
}

export function forecastRows(hours: ForecastHour[], now: number, currentLabel: string) {
  return hours.filter(hour => hour.validUntil > now).map(hour => {
    const start = new Date(hour.validUntil - hourMs)
    const current = start.getTime() <= now
    const clock = start.toTimeString().slice(0, 5)
    return {
      current, time: current ? currentLabel : clock, code: hour.code,
      degrees: Math.round(hour.temperature) + '°C',
      chance: hour.probability === undefined ? '—' : Math.round(hour.probability) + '%',
      amount: hour.precipitation === undefined ? '—' : hour.precipitation.toFixed(1) + ' mm',
    }
  })
}

export type ForecastRow = ReturnType<typeof forecastRows>[number]
