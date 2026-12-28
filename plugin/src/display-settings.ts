export const sizeOptions = ['아주작게', '작게', '보통', '크게'] as const

export const items = {
  date: '날짜 / 제목 - 가수',
  time: '시간',
  steps: '걸음수',
  stepIcon: '걸음 아이콘',
  weatherIcon: '날씨 아이콘',
  temperature: '온도',
} as const

type SizeItem = keyof typeof items
export const sizeItems = Object.keys(items) as SizeItem[]

export type Size = 0 | 1 | 2 | 3
export type DisplaySizes = Record<SizeItem, Size>
export const defaultSizes: DisplaySizes = { date: 2, time: 2, steps: 2, stepIcon: 2, weatherIcon: 2, temperature: 2 }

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
