export const sizeOptions = ['tiny', 'small', 'normal', 'large'] as const

export const sizeItems = ['date', 'time', 'steps', 'stepIcon', 'weatherIcon', 'temperature', 'forecastText'] as const
type SizeItem = typeof sizeItems[number]

export type Size = 0 | 1 | 2 | 3
export type DisplaySizes = Record<SizeItem, Size>
export const defaultSizes: DisplaySizes = { date: 2, time: 2, steps: 2, stepIcon: 2, weatherIcon: 2, temperature: 2, forecastText: 2 }

export function isSize(value: unknown): value is Size {
  return value === 0 || value === 1 || value === 2 || value === 3
}

export function parseSizes(raw: string | null): DisplaySizes | undefined {
  try {
    const value = JSON.parse(raw ?? 'null')
    if (!value || typeof value !== 'object' || Array.isArray(value)) return
    const sizes = { ...defaultSizes }
    for (const item of sizeItems) {
      if (isSize(value[item])) sizes[item] = value[item]
    }
    return sizes
  } catch {
    return undefined
  }
}
