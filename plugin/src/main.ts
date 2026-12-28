import {
  CreateStartUpPageContainer, DeviceConnectType, ImageContainerProperty,
  ImageRawDataUpdate, ImageRawDataUpdateResult, OsEventTypeList, TextContainerProperty, waitForEvenAppBridge,
} from '@evenrealities/even_hub_sdk'
import { makeCanvas, paintClock, paintSteps, paintWeather, panels, weatherKind, type PanelName, type Track } from './hud'
import { defaultSizes, isSize, parseSizes, sizeItems, sizeOptions } from './display-settings'
import {
  dateParts, dateStyles, defaultFormat, effectiveTimeStyle, formatDate, formatTime, languages, locale,
  parseFormat, setFormatField, timeStyles, type FormatSettings, type Language,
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
}

type Bridge = Awaited<ReturnType<typeof waitForEvenAppBridge>>
type Weather = { temperature: number; code: number; validUntil: number }

const stepKey = 'g2.hud.pairing'
const sizeKey = 'g2.hud.sizes'
const formatKey = 'g2.hud.format'
const stepsFormat = new Intl.NumberFormat('en-US')
const compactStepsFormat = new Map<Language, Intl.NumberFormat>()
let bridge: Bridge | undefined
let ready = false
let closing = false
let sending = false
let repaintRequested = false
const painted = new Map<PanelName, string>()
const sent = new Map<PanelName, string>()
let pairing = localRead(stepKey) ?? ''
let weather: Weather | undefined
let steps: { count: number; day: string; updatedAt: number; receivedAt: number; current: boolean } | undefined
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
  return messages[formatting.language][key]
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
].map(({ item, choices }) => {
  const key = item as 'dateParts' | 'dateStyle' | 'timeStyle'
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
const languageButtons = (Object.keys(languages) as Language[]).map(language => {
  const button = document.createElement('button')
  button.type = 'button'
  button.lang = language
  button.textContent = languages[language]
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
  const language = formatting.language
  document.documentElement.lang = locale[language]
  for (const node of translatedNodes) node.textContent = translate(node.dataset.message as Message)
  for (const { language: code, button } of languageButtons) button.setAttribute('aria-pressed', String(code === language))
  for (const { item, label, select } of sizeInputs) {
    label.textContent = translate(item)
    select.replaceChildren(...sizeOptions.map((name, index) => new Option(translate(name), String(index))))
    select.value = String(sizes[item])
  }
  for (const { key, choices, label, select } of formatInputs) {
    label.textContent = translate(key)
    const options = key === 'timeStyle' && language === 'en' ? ['h24', 'h12', 'h12Plain'] as const : choices
    select.replaceChildren(...options.map(choice => {
      const selection = { ...formatting }
      setFormatField(selection, key, choice)
      const example = key === 'timeStyle' ? formatTime(sample, selection) : formatDate(sample, selection)
      return new Option(`${translate(choice)} · ${example}`, choice)
    }))
    select.value = key === 'timeStyle' ? effectiveTimeStyle(language, formatting.timeStyle) : formatting[key]
  }
  renderMessages()
}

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

function render() {
  const now = new Date()
  const date = formatDate(now, formatting)
  const time = formatTime(now, formatting)
  const conditions = demo ? { temperature: 21, code: 2 } :
    weather && now.getTime() < weather.validUntil ? weather : undefined
  const today = steps?.day === dayOf(now) ? steps : undefined
  const language = formatting.language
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
  paint('steps', JSON.stringify([stepsLabel, stale, sizes.stepIcon, sizes.steps]),
    () => paintSteps(canvases.steps, stepsLabel, stale, sizes))
  const header = track ? [track.title, track.artist].filter(Boolean).join(' - ') : date
  const degrees = conditions ? Math.round(conditions.temperature) + '°C' : translate('unavailable')
  preview.ariaLabel = `${header} ${time}, ${translate('weather')} ${translate(weatherKind(conditions?.code) ?? 'unavailable')}, ${translate('temperature')} ${degrees}, ${translate('steps')} ${stepsLabel}`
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
      media = undefined
      weather = undefined
      weatherMessage = undefined
      stepMessage = 'badCode'
      return
    }
    if (!response.ok) throw new Error(`Step service status ${response.status}`)
    const data = await response.json()
    if (pairing !== currentCode) return
    if (data?.source !== 'health-connect') {
      steps = undefined
      media = undefined
      weather = undefined
      weatherMessage = undefined
      stepMessage = 'updateHealth'
      return
    }
    const now = new Date()
    const day = dayOf(now)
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
    media = undefined
    weather = undefined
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
    containerTotalNum: 4,
    imageObject: panelNames.map(name => new ImageContainerProperty(panels[name])),
    textObject: [new TextContainerProperty({
      containerID: 4, containerName: 'input', xPosition: 278, yPosition: 82, width: 20, height: 20,
      borderWidth: 0, paddingLength: 0, content: '', isEventCapture: 1,
    })],
  }))
  if (result !== 0) console.warn('HUD startup page status', result)
  ready = true
  bridge.onEvenHubEvent(event => {
    const type = event.sysEvent?.eventType ?? event.textEvent?.eventType
    if (type === OsEventTypeList.FOREGROUND_ENTER_EVENT) restoreDisplay()
    if (type === OsEventTypeList.DOUBLE_CLICK_EVENT) {
      closing = true
      void bridge!.shutDownPageContainer(1)
    }
    if (type === OsEventTypeList.SYSTEM_EXIT_EVENT || type === OsEventTypeList.ABNORMAL_EXIT_EVENT) closing = true
  })
  bridge.onDeviceStatusChanged(status => {
    if (status.connectType === DeviceConnectType.Connected) restoreDisplay()
  })
  restoreDisplay()
}

if (demo) {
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
