export const languages = { ko: '한국어', en: 'English', ja: '日本語' } as const
export type Language = keyof typeof languages

export const dateParts = ['full', 'monthWeekday', 'dayWeekday'] as const
export const dateStyles = ['textFull', 'textShort', 'numericShort', 'numericLong'] as const
export const metricModes = ['stepsOnly', 'stepsAndPulse', 'pulseOnly'] as const
export const timeStyles = ['h24', 'h12', 'h12Plain', 'units24', 'units12'] as const

export type DateParts = typeof dateParts[number]
type DateStyle = typeof dateStyles[number]
export type TimeStyle = typeof timeStyles[number]
export type FormatSettings = {
  language: Language | 'auto'
  dateParts: DateParts
  dateStyle: DateStyle
  timeStyle: TimeStyle
  metrics: typeof metricModes[number]
}

export const defaultFormat: FormatSettings = {
  language: 'auto', dateParts: 'monthWeekday', dateStyle: 'textShort', timeStyle: 'h24', metrics: 'stepsOnly',
}

export const formatFields = {
  language: ['auto', ...Object.keys(languages)],
  dateParts, dateStyle: dateStyles, timeStyle: timeStyles, metrics: metricModes,
}

export function setFormatField<K extends keyof FormatSettings>(settings: FormatSettings, key: K, value: unknown) {
  const choices: readonly unknown[] = formatFields[key]
  if (!choices.includes(value)) return false
  settings[key] = value as FormatSettings[K]
  return true
}

export function parseFormat(raw: string | null): FormatSettings | undefined {
  try {
    const value = JSON.parse(raw ?? 'null')
    if (!value || typeof value !== 'object' || Array.isArray(value)) return
    const settings = { ...defaultFormat }
    for (const key of Object.keys(formatFields) as (keyof FormatSettings)[]) {
      setFormatField(settings, key, value[key])
    }
    return settings
  } catch {
    return undefined
  }
}

export function resolveLanguage(preference: FormatSettings['language'], browserLanguage = navigator.language): Language {
  if (preference !== 'auto') return preference
  const primary = browserLanguage?.split(/[-_]/)[0]?.toLowerCase()
  return primary === 'ko' || primary === 'ja' ? primary : 'en'
}

export const locale = { ko: 'ko-KR', en: 'en-US', ja: 'ja-JP' } as const
const weekday = {
  ko: new Intl.DateTimeFormat(locale.ko, { weekday: 'short' }),
  en: new Intl.DateTimeFormat(locale.en, { weekday: 'short' }),
  ja: new Intl.DateTimeFormat(locale.ja, { weekday: 'short' }),
}
const englishMonths = {
  textFull: new Intl.DateTimeFormat(locale.en, { month: 'long' }),
  textShort: new Intl.DateTimeFormat(locale.en, { month: 'short' }),
}
const pad = (value: number) => String(value).padStart(2, '0')

export function effectiveTimeStyle(language: Language, style: TimeStyle): TimeStyle {
  return language === 'en' && (style === 'units24' || style === 'units12') ? 'h12' : style
}

export function formatTime(now: Date, settings: FormatSettings) {
  const language = resolveLanguage(settings.language)
  const { timeStyle } = settings
  const hour = now.getHours()
  const minute = now.getMinutes()
  const hour12 = hour % 12 || 12
  const style = effectiveTimeStyle(language, timeStyle)
  if (style === 'h24') return `${pad(hour)}:${pad(minute)}`
  if (style === 'h12Plain') return `${hour12}:${pad(minute)}`
  if (language === 'en') return `${hour12}:${pad(minute)} ${hour < 12 ? 'AM' : 'PM'}`

  const korean = language === 'ko'
  const period = korean ? (hour < 12 ? '오전' : '오후') : (hour < 12 ? '午前' : '午後')
  if (style === 'h12') return `${period} ${hour12}:${pad(minute)}`
  if (style === 'units24') return korean ? `${hour}시 ${pad(minute)}분` : `${hour}時${pad(minute)}分`
  return korean ? `${period} ${hour12}시 ${minute}분` : `${period}${hour12}時${minute}分`
}

export function formatDate(now: Date, settings: FormatSettings) {
  const language = resolveLanguage(settings.language)
  const { dateParts, dateStyle } = settings
  const fullYear = now.getFullYear()
  const shortYear = pad(fullYear % 100)
  const month = now.getMonth() + 1
  const day = now.getDate()
  const week = weekday[language].format(now)
  const full = dateParts === 'full'
  const dayOnly = dateParts === 'dayWeekday'

  if (dateStyle === 'numericShort' || dateStyle === 'numericLong') {
    const short = dateStyle === 'numericShort'
    const year = short ? shortYear : fullYear
    if (language === 'en') {
      const md = short ? `${pad(month)}/${pad(day)}` : `${month}/${day}`
      return full ? `${md}/${year}` : `${week} ${dayOnly ? day : `${month}/${day}`}`
    }
    const divider = language === 'ko' ? (short || !full ? '.' : '-') : '/'
    const md = `${pad(month)}${divider}${pad(day)}`
    return full ? `${year}${divider}${md}` : `${dayOnly ? pad(day) : md}${language === 'ko' ? ' ' : ''}(${week})`
  }

  if (language === 'en') {
    const md = `${englishMonths[dateStyle].format(now)} ${day}`
    return full ? `${md}, ${fullYear}` : `${week}, ${dayOnly ? day : md}`
  }
  const year = dateStyle === 'textShort' ? shortYear : fullYear
  if (language === 'ko') {
    return full ? `${year}년 ${month}월 ${day}일` : `${dayOnly ? '' : `${month}월 `}${day}일 (${week})`
  }
  return full ? `${year}年${month}月${day}日` : `${dayOnly ? '' : `${month}月`}${day}日(${week})`
}
