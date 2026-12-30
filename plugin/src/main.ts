import {
  CreateStartUpPageContainer, DeviceConnectType, ImageContainerProperty,
  ImageRawDataUpdate, ImageRawDataUpdateResult, OsEventTypeList, TextContainerProperty, waitForEvenAppBridge,
} from '@evenrealities/even_hub_sdk'
import {
  clearPanel, makeCanvas, paintClock, paintForecast, paintPulse, paintSteps, paintTimeOnly, paintWeather, panels, weatherKind,
  type PanelName, type Track,
} from './hud'
import { forecastRows, parseForecast, sampleForecast, type ForecastHour } from './forecast'
import { defaultSizes, isSize, parseSizes, sizeItems, sizeOptions } from './display-settings'
import {
  dateParts, dateStyles, defaultFormat, effectiveTimeStyle, formatDate, formatTime, languages, locale, metricModes,
  parseFormat, resolveLanguage, setFormatField, timeStyles, type FormatSettings, type Language,
} from './display-format'
import { messages, type Message } from './translations'

const preview = document.querySelector<HTMLElement>('#hud')!
const codeInput = document.querySelector<HTMLInputElement>('#pairing-code')!
const stepStatus = document.querySelector<HTMLElement>('#step-status')!
const weatherStatus = document.querySelector<HTMLElement>('#weather-status')!
const demo = document.documentElement.dataset.demo === 'true' || new URLSearchParams(location.search).get('demo') === '1'
const panelNames = Object.keys(panels) as PanelName[]
const canvases = {
  weather: makeCanvas('weather', preview),
  clock: makeCanvas('clock', preview),
  steps: makeCanvas('steps', preview),
  forecast: makeCanvas('forecast', preview),
}

type Bridge = Awaited<ReturnType<typeof waitForEvenAppBridge>>
type Weather = { temperature: number; code: number; validUntil: number }

const pulseMaxAgeMs = 10 * 60_000
const stepKey = 'g2.hud.pairing'
const sizeKey = 'g2.hud.sizes'
const formatKey = 'g2.hud.format'
const stepsFormat = new Intl.NumberFormat('en-US')
const compactStepsFormat = new Map<Language, Intl.NumberFormat>()
let bridge: Bridge | undefined
let ready = false
let closing = false
let timeOnly = false
let lastTap = -Infinity
let lastSwipe = -Infinity
let forecastUntil = 0
let forecastTimer: number | undefined
let forecast: ForecastHour[] | undefined
let sending = false
let repaintRequested = false
const painted = new Map<PanelName, string>()
const sent = new Map<PanelName, string>()
let pairing = localRead(stepKey) ?? ''
let weather: Weather | undefined
let steps: { count: number; day: string; updatedAt: number; receivedAt: number; current: boolean } | undefined
let pulse: { bpm: number; measuredAt: number } | undefined
let media: { track: Track; receivedAt: number } | undefined
let polling = false
let sizes = parseSizes(localRead(sizeKey)) ?? { ...defaultSizes }
const editedSizes = new Set<typeof sizeItems[number]>()
let formatting = parseFormat(localRead(formatKey)) ?? { ...defaultFormat }
const editedFormats = new Set<keyof FormatSettings>()
let loadingNativeSettings = false
let settingsWrites = Promise.resolve()
let settingsVersion = 0
let settingsMessage: Message | undefined
let stepMessage: Message | undefined
let weatherMessage: Message | undefined

function translate(key: Message) {
  return messages[resolveLanguage(formatting.language)][key]
}

function renderMessages() {
  const labels: [HTMLElement, Message | undefined][] = [
    [stepStatus, stepMessage], [weatherStatus, weatherMessage],
    [document.querySelector<HTMLElement>('#hud-settings-status')!, settingsMessage],
  ]
  for (const [node, key] of labels) {
    const text = key ? translate(key) : ''
    if (node.textContent !== text) node.textContent = text
  }
}

function localRead(key: string) {
  try {
    return localStorage.getItem(key)
  } catch {
    return null
  }
}

async function save(key: string, value: string) {
  if (bridge) {
    if (!await bridge.setLocalStorage(key, value)) throw new Error('Even storage is unavailable')
  } else {
    localStorage.setItem(key, value)
  }
}

function persistSettings() {
  const version = ++settingsVersion
  if (loadingNativeSettings) return
  const entries: [string, string][] = []
  if (editedSizes.size) entries.push([sizeKey, JSON.stringify(sizes)])
  if (editedFormats.size) entries.push([formatKey, JSON.stringify(formatting)])
  settingsWrites = settingsWrites.then(async () => {
    if (version !== settingsVersion) return
    try {
      for (const [key, value] of entries) await save(key, value)
      if (version === settingsVersion) settingsMessage = 'saved'
    } catch {
      if (version === settingsVersion) settingsMessage = 'saveFailed'
    }
    renderMessages()
  })
}

function makeField(parent: HTMLElement, id: string) {
  const field = document.createElement('div')
  field.className = 'hud-field'
  const label = document.createElement('label')
  const select = document.createElement('select')
  select.id = id
  label.htmlFor = id
  field.append(label, select)
  parent.append(field)
  return { label, select }
}

const sizeGrid = document.querySelector<HTMLElement>('#hud-sizes')!
const sizeInputs = sizeItems.map(item => {
  const { label, select } = makeField(sizeGrid, `hud-size-${item}`)
  select.addEventListener('change', () => {
    const value = Number(select.value)
    if (!isSize(value)) return
    sizes[item] = value
    editedSizes.add(item)
    if (item === 'forecastText' && (demo || forecast?.some(row => row.validUntil > Date.now()))) {
      showForecast()
    }
    render()
    persistSettings()
  })
  return { item, label, select }
})

const sample = new Date(2026, 0, 1, 13, 5)
const formatGrid = document.querySelector<HTMLElement>('#hud-formats')!
const formatInputs = [
  { item: 'dateParts', choices: dateParts },
  { item: 'dateStyle', choices: dateStyles },
  { item: 'timeStyle', choices: timeStyles },
  { item: 'metrics', choices: metricModes },
].map(({ item, choices }) => {
  const key = item as 'dateParts' | 'dateStyle' | 'timeStyle' | 'metrics'
  const { label, select } = makeField(formatGrid, `hud-format-${key}`)
  select.addEventListener('change', () => {
    if (!setFormatField(formatting, key, select.value)) return
    editedFormats.add(key)
    refreshSettingsUI()
    render()
    persistSettings()
  })
  return { key, choices, label, select }
})

const languageMenu = document.querySelector<HTMLDetailsElement>('#language')!
const languageButtons = (['auto', ...Object.keys(languages)] as FormatSettings['language'][]).map(language => {
  const button = document.createElement('button')
  button.type = 'button'
  if (language !== 'auto') {
    button.lang = language
    button.textContent = languages[language]
  }
  button.addEventListener('click', () => {
    formatting.language = language
    editedFormats.add('language')
    refreshSettingsUI()
    render()
    persistSettings()
    languageMenu.open = false
    languageMenu.querySelector('summary')?.focus()
  })
  document.querySelector('#language-options')!.append(button)
  return { language, button }
})
const translatedNodes = document.querySelectorAll<HTMLElement>('[data-message]')

function refreshSettingsUI() {
  const language = resolveLanguage(formatting.language)
  document.documentElement.lang = locale[language]
  for (const node of translatedNodes) node.textContent = translate(node.dataset.message as Message)
  for (const { language: code, button } of languageButtons) {
    if (code === 'auto') button.textContent = translate('automatic')
    button.setAttribute('aria-pressed', String(code === formatting.language))
  }
  for (const { item, label, select } of sizeInputs) {
    label.textContent = translate(item)
    select.replaceChildren(...sizeOptions.map((name, index) => new Option(translate(name), String(index))))
    select.value = String(sizes[item])
  }
  for (const { key, choices, label, select } of formatInputs) {
    label.textContent = translate(key)
    const options = key === 'timeStyle' && language === 'en' ? ['h24', 'h12', 'h12Plain'] as const : choices
    select.replaceChildren(...options.map(choice => {
      if (key === 'metrics') return new Option(translate(choice), choice)
      const selection = { ...formatting }
      setFormatField(selection, key, choice)
      const example = key === 'timeStyle' ? formatTime(sample, selection) : formatDate(sample, selection)
      return new Option(`${translate(choice)} · ${example}`, choice)
    }))
    select.value = key === 'timeStyle' ? effectiveTimeStyle(language, formatting.timeStyle) : formatting[key]
  }
  renderMessages()
}

window.addEventListener('languagechange', () => {
  if (formatting.language !== 'auto') return
  refreshSettingsUI()
  render()
})

function dayOf(now: Date) {
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
}

function paint(name: PanelName, key: string, draw: () => void) {
  if (painted.get(name) === key) return
  draw()
  painted.set(name, key)
  repaintRequested = true
}

async function pushToGlasses() {
  if (!bridge || !ready || closing || sending) return
  sending = true
  try {
    do {
      repaintRequested = false
      for (const name of panelNames) {
        const key = painted.get(name)
        if (closing || key === undefined || sent.get(name) === key) continue
        const png = canvases[name].canvas.toDataURL('image/png').split(',')[1]
        const imageData = Uint8Array.from(atob(png), byte => byte.charCodeAt(0))
        const { containerID, containerName } = panels[name]
        const result = await bridge.updateImageRawData(new ImageRawDataUpdate({ containerID, containerName, imageData }))
        if (result === ImageRawDataUpdateResult.success) sent.set(name, key)
      }
    } while (repaintRequested && !closing)
  } catch (error) {
    console.warn('HUD image update failed', error)
  } finally {
    sending = false
  }
}

function hideForecast() {
  forecastUntil = 0
  window.clearTimeout(forecastTimer)
  forecastTimer = undefined
}

function showForecast() {
  hideForecast()
  forecastUntil = Date.now() + 5_000
  forecastTimer = window.setTimeout(() => {
    hideForecast()
    if (!closing) render()
  }, 5_000)
}

function toggleForecast() {
  if (closing) return
  if (forecastUntil > Date.now()) hideForecast()
  else showForecast()
  render()
}

function renderForecast(now: Date) {
  if (now.getTime() >= forecastUntil) {
    paint('forecast', 'blank', () => clearPanel(canvases.forecast))
    return ''
  }
  const hours = demo ? sampleForecast(now) : forecast ?? []
  const rows = forecastRows(hours, now.getTime(), translate('now'))
  const empty = translate(forecast === undefined && weather ? 'forecastUpgrade' : 'forecastMissing')
  paint('forecast', JSON.stringify([rows, empty, sizes.forecastText]),
    () => paintForecast(canvases.forecast, rows, empty, sizes.forecastText))
  const summary = rows.map(row =>
    [row.time, translate(weatherKind(row.code) ?? 'unavailable'), row.degrees, row.chance, row.amount].join(' '),
  ).join(', ')
  return ', ' + (summary ? translate('forecast') + ' ' + summary : empty)
}

function render() {
  const now = new Date()
  const forecastLabel = renderForecast(now)
  const time = formatTime(now, formatting)
  if (timeOnly) {
    // Send opaque black frames once to erase the previous side images on the glasses.
    paint('weather', 'blank', () => clearPanel(canvases.weather))
    paint('steps', 'blank', () => clearPanel(canvases.steps))
    paint('clock', JSON.stringify(['timeOnly', time, sizes.time]),
      () => paintTimeOnly(canvases.clock, time, sizes.time))
    preview.ariaLabel = time + forecastLabel
    renderMessages()
    void pushToGlasses()
    return
  }
  const date = formatDate(now, formatting)
  const conditions = demo ? { temperature: 21, code: 2 } :
    weather && now.getTime() < weather.validUntil ? weather : undefined
  const today = steps?.day === dayOf(now) ? steps : undefined
  const language = resolveLanguage(formatting.language)
  if (today && today.count >= 1_000_000 && !compactStepsFormat.has(language)) {
    compactStepsFormat.set(language, new Intl.NumberFormat(locale[language], { notation: 'compact' }))
  }
  const stepFormatter = today && today.count >= 1_000_000 ? compactStepsFormat.get(language)! : stepsFormat
  const stepsLabel = demo ? '6,482' : today ? stepFormatter.format(today.count) : '—'
  const track = media && now.getTime() - media.receivedAt < 4_000 ? media.track : undefined
  const stale = !demo && !!today && (
    !today.current || now.getTime() - today.receivedAt >= 10_000 || now.getTime() - today.updatedAt >= 45_000
  )
  paint('weather', JSON.stringify([conditions?.temperature, conditions?.code, sizes.weatherIcon, sizes.temperature]),
    () => paintWeather(canvases.weather, conditions, sizes))
  paint('clock', JSON.stringify([track ?? date, time, sizes.date, sizes.time]),
    () => paintClock(canvases.clock, date, time, track, sizes))
  const metrics = formatting.metrics
  const pulseLabel = demo ? '72' : pulse && now.getTime() - pulse.measuredAt <= pulseMaxAgeMs ? String(pulse.bpm) : '—'
  const visibleSteps = metrics === 'pulseOnly' ? undefined : stepsLabel
  const visiblePulse = metrics === 'stepsOnly' ? undefined : pulseLabel
  paint('steps', JSON.stringify([visibleSteps, visiblePulse, stale, sizes.stepIcon, sizes.steps]), () => {
    if (visiblePulse === undefined) paintSteps(canvases.steps, stepsLabel, stale, sizes)
    else paintPulse(canvases.steps, visiblePulse, visibleSteps, stale, sizes)
  })
  const header = track ? [track.title, track.artist].filter(Boolean).join(' - ') : date
  const degrees = conditions ? Math.round(conditions.temperature) + '°C' : translate('unavailable')
  const stepLabel = visibleSteps === undefined ? '' : `, ${translate('steps')} ${visibleSteps}`
  const heartLabel = visiblePulse === undefined ? '' : `, ${translate('pulse')} ${visiblePulse} bpm`
  preview.ariaLabel = `${header} ${time}, ${translate('weather')} ${translate(weatherKind(conditions?.code) ?? 'unavailable')}, ${translate('temperature')} ${degrees}${stepLabel}${heartLabel}${forecastLabel}`
  renderMessages()
  void pushToGlasses()
}

async function receiveSteps() {
  if (demo || closing || polling) return
  if (!pairing) {
    weatherMessage = 'pairWeather'
    stepMessage = 'pairSteps'
    renderMessages()
    return
  }
  const currentCode = pairing
  polling = true
  try {
    const response = await fetch('http://127.0.0.1:8765/steps', {
      headers: { Authorization: `Bearer ${currentCode}` },
      signal: AbortSignal.timeout(1500),
      cache: 'no-store',
    })
    if (pairing !== currentCode) return
    if (response.status === 401) {
      steps = undefined
      pulse = undefined
      media = undefined
      weather = undefined
      forecast = undefined
      weatherMessage = undefined
      stepMessage = 'badCode'
      return
    }
    if (!response.ok) throw new Error(`Step service status ${response.status}`)
    const data = await response.json()
    if (pairing !== currentCode) return
    const samsung = data?.source === 'samsung-health'
    if (!samsung && data?.source !== 'health-connect') {
      steps = undefined
      pulse = undefined
      media = undefined
      weather = undefined
      forecast = undefined
      weatherMessage = undefined
      stepMessage = 'updateHealth'
      return
    }
    const now = new Date()
    const day = dayOf(now)
    const heart = data.heartRate
    pulse = samsung && Number.isInteger(heart?.bpm) && heart.bpm > 0 && heart.bpm <= 300 &&
      Number.isSafeInteger(heart.measuredAt) && heart.measuredAt > 0 && heart.measuredAt <= now.getTime()
      ? { bpm: heart.bpm, measuredAt: heart.measuredAt } : undefined
    forecast = data.weatherEnabled && Array.isArray(data.forecast)
      ? parseForecast(data.forecast, now.getTime()) : undefined
    const cached = data.weather
    weather = Number.isFinite(cached?.temperature) && Number.isInteger(cached?.code)
      && Number.isSafeInteger(cached?.validUntil) && cached.validUntil > now.getTime()
      ? { temperature: Math.round(cached.temperature), code: cached.code, validUntil: cached.validUntil }
      : undefined
    if (data.weatherEnabled === undefined) {
      weatherMessage = 'updateWeather'
    } else if (!data.weatherEnabled) {
      weatherMessage = 'enableWeather'
    } else {
      weatherMessage = weather ? 'cachedWeather' : 'waitingWeather'
    }
    const title = typeof data.media?.title === 'string' ? data.media.title.trim().slice(0, 256) : ''
    const artist = typeof data.media?.artist === 'string' ? data.media.artist.trim().slice(0, 256) : undefined
    media = title ? { track: { title, artist }, receivedAt: now.getTime() } : undefined
    const hasCount = Number.isSafeInteger(data.count) && data.count >= 0 && data.count <= 99999999
    const hasTimestamp = Number.isSafeInteger(data.updatedAt) && data.updatedAt > 0 && data.updatedAt <= now.getTime()
    steps = data.day === day && hasCount && hasTimestamp
      ? { count: data.count, day, updatedAt: data.updatedAt, receivedAt: now.getTime(), current: data.status === 'ok' }
      : undefined
    if (samsung) {
      stepMessage = data.status === 'ok' ? 'samsungSteps' : 'checkSamsung'
      return
    }
    switch (data.status) {
      case 'ok':
        stepMessage = steps ? 'todaySteps' : 'waitingSteps'
        break
      case 'no_data':
        stepMessage = 'noSteps'
        break
      case 'permission_required':
        stepMessage = 'permissionSteps'
        break
      case 'foreground_required':
        stepMessage = 'backgroundSteps'
        break
      case 'unavailable':
        stepMessage = 'unavailableSteps'
        break
      case 'stopped':
        stepMessage = 'stoppedSteps'
        break
      case 'rate_limited':
        stepMessage = 'limitedSteps'
        break
      default:
        stepMessage = 'checkingHealth'
    }
  } catch {
    if (pairing === currentCode) stepMessage = 'waitingCompanion'
  } finally {
    polling = false
    render()
  }
}

document.querySelector<HTMLFormElement>('#pairing')!.addEventListener('submit', async event => {
  event.preventDefault()
  const value = codeInput.value.trim().toLowerCase()
  if (!/^[a-f0-9]{32}$/.test(value)) return
  try {
    await save(stepKey, value)
    pairing = value
    codeInput.value = ''
    steps = undefined
    pulse = undefined
    media = undefined
    weather = undefined
    forecast = undefined
    render()
    void receiveSteps()
  } catch {
    stepMessage = 'pairingFailed'
    renderMessages()
  }
})

function restoreDisplay() {
  sent.clear()
  render()
  void receiveSteps()
}

async function connectGlasses() {
  bridge = await waitForEvenAppBridge()
  loadingNativeSettings = true
  const [storedPairing, storedSizes, storedFormat] = await Promise.all(
    [stepKey, sizeKey, formatKey].map(key => bridge!.getLocalStorage(key).catch(() => '')),
  )
  const savedSizes = parseSizes(storedSizes)
  if (savedSizes) {
    for (const item of sizeItems) {
      if (!editedSizes.has(item)) sizes[item] = savedSizes[item]
    }
  }
  const savedFormat = parseFormat(storedFormat)
  if (savedFormat) {
    for (const key of Object.keys(savedFormat) as (keyof FormatSettings)[]) {
      if (!editedFormats.has(key)) setFormatField(formatting, key, savedFormat[key])
    }
  }
  loadingNativeSettings = false
  refreshSettingsUI()
  if (editedSizes.size || editedFormats.size) persistSettings()
  pairing = storedPairing || pairing
  const result = await bridge.createStartUpPageContainer(new CreateStartUpPageContainer({
    containerTotalNum: panelNames.length + 1,
    // Keep the SDK's input target behind the opaque corner of the weather image.
    imageObject: panelNames.map((name, i) => new ImageContainerProperty({ ...panels[name], zOrderIndex: i + 1 })),
    textObject: [new TextContainerProperty({
      containerID: 4, containerName: 'input', xPosition: panels.weather.xPosition, yPosition: panels.weather.yPosition,
      width: 20, height: 20, zOrderIndex: 0, textColor: 0, borderColor: 0,
      borderWidth: 0, paddingLength: 0, content: ' ', isEventCapture: 1,
    })],
  }))
  if (result !== 0) console.warn('HUD startup page status', result)
  ready = true
  bridge.onEvenHubEvent(event => {
    if (closing) return
    const input = event.sysEvent ?? event.textEvent
    if (!input) return
    // CLICK_EVENT is protobuf value zero and can be omitted from the input payload.
    const type = input.eventType ?? OsEventTypeList.CLICK_EVENT
    if (type === OsEventTypeList.SCROLL_TOP_EVENT || type === OsEventTypeList.SCROLL_BOTTOM_EVENT) {
      const now = performance.now()
      if (now - lastSwipe < 200) return
      lastSwipe = now
      toggleForecast()
      return
    }
    if (type === OsEventTypeList.CLICK_EVENT) {
      // A single physical tap can be forwarded as both a system and a text event.
      const now = performance.now()
      if (now - lastTap < 150) return
      lastTap = now
      hideForecast()
      timeOnly = !timeOnly
      render()
    }
    if (type === OsEventTypeList.FOREGROUND_ENTER_EVENT) restoreDisplay()
    if (type === OsEventTypeList.FOREGROUND_EXIT_EVENT || type === OsEventTypeList.DOUBLE_CLICK_EVENT ||
        type === OsEventTypeList.SYSTEM_EXIT_EVENT || type === OsEventTypeList.ABNORMAL_EXIT_EVENT) hideForecast()
    if (type === OsEventTypeList.DOUBLE_CLICK_EVENT) {
      // The host can cancel this prompt. Stop processing only on an exit event.
      void bridge!.shutDownPageContainer(1).catch(error => console.warn('Unable to open the Even Hub exit prompt', error))
    }
    if (type === OsEventTypeList.SYSTEM_EXIT_EVENT || type === OsEventTypeList.ABNORMAL_EXIT_EVENT) closing = true
  })
  bridge.onDeviceStatusChanged(status => {
    if (status.connectType === DeviceConnectType.Connected) restoreDisplay()
  })
  restoreDisplay()
}

if (demo) {
  preview.style.cursor = 'pointer'
  preview.style.touchAction = 'pan-x'
  preview.addEventListener('pointerdown', event => {
    if (event.isPrimary && event.button === 0) preview.setPointerCapture(event.pointerId)
  })
  preview.addEventListener('pointerup', event => {
    if (preview.hasPointerCapture(event.pointerId)) toggleForecast()
  })
  document.querySelector<HTMLElement>('#demo-label')!.hidden = false
  document.querySelector<HTMLElement>('#pairing')!.hidden = true
}
refreshSettingsUI()
render()
void receiveSteps()
setInterval(() => {
  if (closing) return
  render()
  void receiveSteps()
}, 1000)
function startGlassesBridge() {
  if (bridge) return
  void connectGlasses().catch(error => console.warn('Even Hub bridge unavailable', error))
}

if ('flutter_inappwebview' in window) startGlassesBridge()
else window.addEventListener('flutterInAppWebViewPlatformReady', startGlassesBridge, { once: true })
