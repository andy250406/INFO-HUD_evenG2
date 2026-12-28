import {
  AppLocationAccuracy, CreateStartUpPageContainer, DeviceConnectType, ImageContainerProperty,
  ImageRawDataUpdate, ImageRawDataUpdateResult, OsEventTypeList, TextContainerProperty, waitForEvenAppBridge,
} from '@evenrealities/even_hub_sdk'
import { makeCanvas, paintClock, paintSteps, paintWeather, panels, weatherLabel, type PanelName, type Track } from './hud'
import { defaultSizes, isSize, items, parseSizes, sizeItems, sizeOptions } from './display-settings'

const preview = document.querySelector<HTMLElement>('#hud')!
const codeInput = document.querySelector<HTMLInputElement>('#pairing-code')!
const stepStatus = document.querySelector<HTMLElement>('#step-status')!
const weatherStatus = document.querySelector<HTMLElement>('#weather-status')!
const weatherButton = document.querySelector<HTMLButtonElement>('#weather')!
const demo = new URLSearchParams(location.search).get('demo') === '1'
const panelNames = Object.keys(panels) as PanelName[]
const canvases = {
  weather: makeCanvas('weather', preview),
  clock: makeCanvas('clock', preview),
  steps: makeCanvas('steps', preview),
}

type Bridge = Awaited<ReturnType<typeof waitForEvenAppBridge>>
type Position = { latitude: number; longitude: number }
type Weather = { temperature: number; code: number; fetchedAt: number }

const stepKey = 'g2.hud.pairing'
const positionKey = 'g2.hud.position'
const weatherKey = 'g2.hud.weather'
const sizeKey = 'g2.hud.sizes'
const weatherLifetime = 60 * 60_000
const timeFormat = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })
const dateFormat = new Intl.DateTimeFormat('en-US', { month: 'short', day: 'numeric', weekday: 'short' })
const stepsFormat = new Intl.NumberFormat('en-US')
const compactStepsFormat = new Intl.NumberFormat('en-US', { notation: 'compact' })
let bridge: Bridge | undefined
let ready = false
let closing = false
let sending = false
let repaintRequested = false
const painted = new Map<PanelName, string>()
const sent = new Map<PanelName, string>()
let pairing = localRead(stepKey) ?? ''
let position = parsePosition(localRead(positionKey))
let weather = parseWeather(localRead(weatherKey))
let steps: { count: number; day: string; updatedAt: number; receivedAt: number; current: boolean } | undefined
let media: { track: Track; receivedAt: number } | undefined
let polling = false
let fetchingWeather = false
let sizes = parseSizes(localRead(sizeKey)) ?? { ...defaultSizes }
const editedSizes = new Set<typeof sizeItems[number]>()
let loadingNativeSizes = false
let sizeWrites = Promise.resolve()
let sizeVersion = 0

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

function persistSizes() {
  const version = ++sizeVersion
  if (loadingNativeSizes) return
  const value = JSON.stringify(sizes)
  const status = document.querySelector<HTMLElement>('#hud-size-status')!
  sizeWrites = sizeWrites.then(async () => {
    if (version !== sizeVersion) return
    try {
      await save(sizeKey, value)
      if (version === sizeVersion) status.textContent = '크기 설정을 저장했습니다.'
    } catch {
      if (version === sizeVersion) status.textContent = '크기 설정을 저장하지 못했습니다.'
    }
  })
}

const sizeGrid = document.querySelector<HTMLElement>('#hud-sizes')!
const sizeInputs = sizeItems.map(item => {
  const field = document.createElement('div')
  field.className = 'hud-size'
  const label = document.createElement('label')
  const select = document.createElement('select')
  select.id = `hud-size-${item}`
  label.htmlFor = select.id
  label.textContent = items[item]
  select.replaceChildren(...sizeOptions.map((name, index) => new Option(name, String(index))))
  select.value = String(sizes[item])
  select.addEventListener('change', () => {
    const value = Number(select.value)
    if (!isSize(value)) return
    sizes[item] = value
    editedSizes.add(item)
    render()
    persistSizes()
  })
  field.append(label, select)
  sizeGrid.append(field)
  return { item, select }
})

function parsePosition(raw: string | null): Position | undefined {
  try {
    const value = JSON.parse(raw ?? 'null')
    if (value && Number.isFinite(value.latitude) && Math.abs(value.latitude) <= 90 &&
      Number.isFinite(value.longitude) && Math.abs(value.longitude) <= 180) return value
  } catch {
    return undefined
  }
}

function parseWeather(raw: string | null): Weather | undefined {
  try {
    const value = JSON.parse(raw ?? 'null')
    if (value && Number.isFinite(value.temperature) && Number.isInteger(value.code) && Number.isFinite(value.fetchedAt)) return value
  } catch {
    return undefined
  }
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
  const date = dateFormat.format(now).replace(',', '')
  const time = timeFormat.format(now)
  const conditions = demo ? { temperature: 21, code: 2 } :
    weather && Date.now() - weather.fetchedAt < weatherLifetime ? weather : undefined
  const today = steps?.day === dayOf(now) ? steps : undefined
  const format = today && today.count >= 1_000_000 ? compactStepsFormat : stepsFormat
  const stepsLabel = demo ? '6,482' : today ? format.format(today.count) : '—'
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
  const degrees = conditions ? Math.round(conditions.temperature) + '°C' : '미수신'
  preview.ariaLabel = `${header} ${time}, 날씨 ${weatherLabel(conditions?.code)}, 기온 ${degrees}, 걸음수 ${stepsLabel}`
  void pushToGlasses()
}

async function receiveSteps() {
  if (demo || closing || polling) return
  if (!pairing) {
    stepStatus.textContent = '보조 앱에서 Health Connect를 연결하고 연결 코드를 입력하세요.'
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
      stepStatus.textContent = '연결 코드를 확인하세요.'
      return
    }
    if (!response.ok) throw new Error(`Step service status ${response.status}`)
    const data = await response.json()
    if (pairing !== currentCode) return
    if (data?.source !== 'health-connect') {
      steps = undefined
      media = undefined
      stepStatus.textContent = 'Android 보조 앱을 Health Connect 지원 버전으로 업데이트하세요.'
      return
    }
    const now = new Date()
    const day = dayOf(now)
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
        stepStatus.textContent = steps ? 'Health Connect에서 가져온 오늘 걸음수' : '오늘 걸음수를 확인하는 중…'
        break
      case 'no_data':
        stepStatus.textContent = 'Health Connect에 오늘 걸음 기록이 없습니다. 삼성 헬스의 걸음수 공유를 확인하세요.'
        break
      case 'permission_required':
        stepStatus.textContent = '보조 앱에서 Health Connect 걸음수 읽기를 허용하세요.'
        break
      case 'foreground_required':
        stepStatus.textContent = '백그라운드 읽기 권한이 필요합니다. 지원하지 않는 휴대폰에서는 보조 앱을 열어 갱신하세요.'
        break
      case 'unavailable':
        stepStatus.textContent = '보조 앱에서 Health Connect 설치 또는 업데이트 상태를 확인하세요.'
        break
      case 'rate_limited':
        stepStatus.textContent = 'Health Connect의 요청 제한으로 잠시 기다린 뒤 다시 확인합니다.'
        break
      default:
        stepStatus.textContent = 'Health Connect 연결을 확인하는 중…'
    }
  } catch {
    if (pairing === currentCode) stepStatus.textContent = '보조 앱 연결 대기 중. 휴대폰에서 HUD 동기화가 켜져 있는지 확인하세요.'
  } finally {
    polling = false
    render()
  }
}

async function refreshWeather(coordinates: Position) {
  if (demo || closing || fetchingWeather) return
  fetchingWeather = true
  weatherStatus.textContent = '현재 날씨를 가져오는 중…'
  try {
    const endpoint = new URL('https://api.open-meteo.com/v1/forecast')
    endpoint.search = new URLSearchParams({
      latitude: coordinates.latitude.toFixed(2),
      longitude: coordinates.longitude.toFixed(2),
      current: 'temperature_2m,weather_code',
      temperature_unit: 'celsius',
    }).toString()
    const response = await fetch(endpoint, { signal: AbortSignal.timeout(8000) })
    if (!response.ok) throw new Error(`Weather status ${response.status}`)
    const { current } = await response.json()
    if (!Number.isFinite(current?.temperature_2m) || !Number.isInteger(current?.weather_code)) {
      throw new Error('Unavailable weather data')
    }
    weather = { temperature: current.temperature_2m, code: current.weather_code, fetchedAt: Date.now() }
    weatherStatus.textContent = '현재 위치 날씨를 갱신했습니다.'
    await save(weatherKey, JSON.stringify(weather))
  } catch {
    weatherStatus.textContent = '날씨를 가져오지 못했습니다. 인터넷 연결을 확인하세요.'
  } finally {
    fetchingWeather = false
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
    render()
    void receiveSteps()
  } catch {
    stepStatus.textContent = '연결 코드를 저장하지 못했습니다.'
  }
})

weatherButton.addEventListener('click', async () => {
  if (demo) return
  weatherButton.disabled = true
  try {
    const options = { accuracy: AppLocationAccuracy.Low, timeoutMs: 8000 }
    const found = bridge ? await bridge.getAppLocation(options) :
      await new Promise<Position>((resolve, reject) => {
        navigator.geolocation.getCurrentPosition(result => resolve(result.coords), reject, { timeout: 8000 })
      })
    if (!found) throw new Error('Location is unavailable')
    position = { latitude: Number(found.latitude.toFixed(2)), longitude: Number(found.longitude.toFixed(2)) }
    await save(positionKey, JSON.stringify(position))
    await refreshWeather(position)
  } catch {
    weatherStatus.textContent = '위치를 가져오지 못했습니다. 위치 권한을 확인하세요.'
  } finally {
    weatherButton.disabled = false
  }
})

function restoreDisplay() {
  sent.clear()
  render()
  void receiveSteps()
}

async function connectGlasses() {
  bridge = await waitForEvenAppBridge()
  loadingNativeSizes = true
  const [storedPairing, storedPosition, storedWeather, storedSizes] = await Promise.all(
    [stepKey, positionKey, weatherKey, sizeKey].map(key => bridge!.getLocalStorage(key).catch(() => '')),
  )
  const savedSizes = parseSizes(storedSizes)
  if (savedSizes) {
    for (const { item, select } of sizeInputs) {
      if (!editedSizes.has(item)) sizes[item] = savedSizes[item]
      select.value = String(sizes[item])
    }
  }
  loadingNativeSizes = false
  if (editedSizes.size) persistSizes()
  pairing = storedPairing || pairing
  position = parsePosition(storedPosition) ?? position
  weather = parseWeather(storedWeather) ?? weather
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
  if (position && (!weather || Date.now() - weather.fetchedAt >= 15 * 60_000)) void refreshWeather(position)
}

if (demo) {
  document.querySelector<HTMLElement>('#demo-label')!.hidden = false
  document.querySelector<HTMLElement>('#pairing')!.hidden = true
  weatherButton.hidden = true
} else {
  weatherStatus.textContent = position ? '저장된 위치의 날씨를 표시합니다.' : '날씨를 표시하려면 현재 위치를 불러오세요.'
}
render()
void receiveSteps()
if (position && !demo && !weather) void refreshWeather(position)
setInterval(() => {
  if (closing) return
  render()
  void receiveSteps()
}, 1000)
setInterval(() => {
  if (position) void refreshWeather(position)
}, 15 * 60_000)
function startGlassesBridge() {
  if (bridge) return
  void connectGlasses().catch(error => console.warn('Even Hub bridge unavailable', error))
}

if ('flutter_inappwebview' in window) startGlassesBridge()
else window.addEventListener('flutterInAppWebViewPlatformReady', startGlassesBridge, { once: true })
