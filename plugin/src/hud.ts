import type { ForecastRow } from './forecast'
import type { DisplaySizes } from './display-settings'

const viewportWidth = 576
const viewportHeight = 288
const topRow = 17
const bottomRows = [40, 44, 48, 50] as const

export const panels = {
  weather: { containerID: 1, containerName: 'weather', xPosition: 12, yPosition: 12, width: 108, height: 66 },
  clock: { containerID: 2, containerName: 'clock', xPosition: 144, yPosition: 12, width: viewportWidth / 2, height: 66 },
  steps: { containerID: 3, containerName: 'steps', xPosition: 456, yPosition: 12, width: 108, height: 66 },
  forecast: { containerID: 5, containerName: 'forecast', xPosition: 144, yPosition: 104, width: 288, height: 144 },
} as const

export type PanelName = keyof typeof panels
export type Track = { title: string; artist?: string }

const pixels = {
  date: [12, 15, 18, 24],
  time: [14, 18, 23, 30],
  steps: [13, 17, 21, 28],
  stepIcon: [14, 19, 24, 32],
  weatherIcon: [16, 21, 26, 32],
  temperature: [13, 16, 20, 26],
  forecastText: [12, 14, 16, 19],
} as const

const weatherCodes = {
  sun: [0],
  partlyCloudy: [1, 2],
  cloud: [3],
  fog: [45, 48],
  rain: [51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99],
  snow: [71, 73, 75, 77, 85, 86],
} satisfies Record<string, number[]>

type WeatherKind = keyof typeof weatherCodes
const weatherKinds = Object.keys(weatherCodes) as WeatherKind[]
export function weatherKind(code?: number) {
  return weatherKinds.find(kind => code !== undefined && weatherCodes[kind].includes(code))
}

export function makeCanvas(name: PanelName, preview: HTMLElement) {
  const panel = panels[name]
  const canvas = document.createElement('canvas')
  canvas.width = panel.width
  canvas.height = panel.height
  canvas.style.left = `${100 * panel.xPosition / viewportWidth}%`
  canvas.style.top = `${100 * panel.yPosition / viewportHeight}%`
  canvas.style.width = `${100 * panel.width / viewportWidth}%`
  canvas.style.height = `${100 * panel.height / viewportHeight}%`
  preview.append(canvas)
  const context = canvas.getContext('2d')
  if (!context) throw new Error('Canvas 2D is unavailable')
  return context
}

export function clearPanel(context: CanvasRenderingContext2D) {
  context.fillStyle = '#000'
  context.fillRect(0, 0, context.canvas.width, context.canvas.height)
  context.textAlign = 'center'
  context.textBaseline = 'middle'
}

function font(context: CanvasRenderingContext2D, size: number) {
  context.font = `600 ${size}px sans-serif`
}

function text(context: CanvasRenderingContext2D, label: string, y: number, size: number, brightness = '#e6e6e6') {
  font(context, size)
  context.fillStyle = brightness
  context.fillText(label, context.canvas.width / 2, y, context.canvas.width - 8)
}

function sun(context: CanvasRenderingContext2D, x: number, y: number, radius: number) {
  context.beginPath()
  context.arc(x, y, radius, 0, 2 * Math.PI)
  for (let index = 0; index < 8; index++) {
    const angle = index * Math.PI / 4
    context.moveTo(x + Math.cos(angle) * radius * 1.45, y + Math.sin(angle) * radius * 1.45)
    context.lineTo(x + Math.cos(angle) * radius * 1.85, y + Math.sin(angle) * radius * 1.85)
  }
  context.stroke()
}

function cloud(context: CanvasRenderingContext2D, x: number, y: number) {
  context.beginPath()
  context.moveTo(x + 7, y + 13)
  context.bezierCurveTo(x + 1, y + 13, x + 1, y + 5, x + 7, y + 5)
  context.bezierCurveTo(x + 8, y - 1, x + 17, y - 1, x + 19, y + 4)
  context.bezierCurveTo(x + 24, y + 3, x + 28, y + 7, x + 25, y + 11)
  context.bezierCurveTo(x + 24, y + 13, x + 22, y + 13, x + 20, y + 13)
  context.closePath()
  context.fill()
  context.stroke()
}

function weatherSymbol(
  context: CanvasRenderingContext2D, kind: WeatherKind | undefined, size: number,
  centerX = context.canvas.width / 2, centerY = topRow,
) {
  context.save()
  context.translate(centerX - size / 2, centerY - size / 2)
  context.scale(size / 32, size / 32)
  context.lineWidth = 1.9
  context.lineCap = 'round'
  context.lineJoin = 'round'
  context.strokeStyle = '#e6e6e6'
  context.fillStyle = '#000'
  if (kind === 'sun') {
    sun(context, 16, 16, 6.5)
  } else if (kind === 'partlyCloudy') {
    sun(context, 11, 11, 4.5)
    cloud(context, 3, 13)
  } else if (kind === 'cloud') {
    cloud(context, 2, 9)
  } else {
    context.beginPath()
    if (kind === 'fog') {
      for (const y of [10, 16, 22]) {
        context.moveTo(5, y)
        context.lineTo(27, y)
      }
    } else if (!kind) {
      context.moveTo(9, 16)
      context.lineTo(23, 16)
    } else {
      cloud(context, 2, 3)
      context.beginPath()
      for (const x of [10, 16, 22]) {
        context.moveTo(x, 22)
        if (kind === 'rain') {
          context.lineTo(x - 3, 28)
        } else {
          context.lineTo(x, 27)
          context.moveTo(x - 1.8, 24.5)
          context.lineTo(x + 1.8, 24.5)
        }
      }
    }
    context.stroke()
  }
  context.restore()
}

export function paintForecast(
  context: CanvasRenderingContext2D, rows: ForecastRow[], empty: string, size: DisplaySizes['forecastText'],
) {
  const fontSize = pixels.forecastText[size]
  clearPanel(context)
  if (!rows.length) {
    text(context, empty, context.canvas.height / 2, fontSize)
    return
  }
  const first = (context.canvas.height - 24 * (rows.length - 1)) / 2
  font(context, fontSize)
  rows.forEach((row, index) => {
    const y = first + 24 * index
    context.fillStyle = row.current ? '#fff' : '#d4d4d4'
    context.textAlign = 'center'
    context.fillText(row.time, 30, y, 56)
    weatherSymbol(context, weatherKind(row.code), 21, 78, y)
    context.textAlign = 'right'
    context.fillText(row.degrees, 146, y, 50)
    context.fillText(row.chance, 206, y, 50)
    context.fillText(row.amount, 286, y, 70)
  })
}

export function paintWeather(
  context: CanvasRenderingContext2D,
  weather: { temperature: number; code: number } | undefined,
  sizes: Pick<DisplaySizes, 'weatherIcon' | 'temperature'>,
) {
  clearPanel(context)
  weatherSymbol(context, weatherKind(weather?.code), pixels.weatherIcon[sizes.weatherIcon])
  text(context, weather ? `${Math.round(weather.temperature)}°C` : '—°C', bottomRows[sizes.temperature], pixels.temperature[sizes.temperature])
}

const segmenter = typeof Intl.Segmenter === 'function' ? new Intl.Segmenter() : undefined
function glyphs(label: string) {
  return segmenter ? Array.from(segmenter.segment(label), part => part.segment) : Array.from(label)
}

function shorten(context: CanvasRenderingContext2D, label: string, width: number) {
  if (context.measureText(label).width <= width) return label
  const parts = glyphs(label)
  while (parts.length && context.measureText(parts.join('') + '…').width > width) parts.pop()
  return parts.join('').trimEnd() + '…'
}

function fitTrack(context: CanvasRenderingContext2D, track: Track, width: number) {
  if (!track.artist) return shorten(context, track.title, width)
  const separator = ' - '
  const full = track.title + separator + track.artist
  if (context.measureText(full).width <= width) return full

  const titleStart = glyphs(track.title)[0] ?? ''
  const minimumTitle = track.title === titleStart ? titleStart : titleStart + '…'
  const artistWidth = width - context.measureText(minimumTitle + separator).width
  const artist = shorten(context, track.artist, artistWidth)
  const title = shorten(context, track.title, width - context.measureText(separator + artist).width)
  return title + separator + artist
}

export function paintTimeOnly(context: CanvasRenderingContext2D, time: string, size: DisplaySizes['time']) {
  clearPanel(context)
  text(context, time, topRow, pixels.time[size], '#d4d4d4')
}

export function paintClock(
  context: CanvasRenderingContext2D, date: string, time: string, track: Track | undefined,
  sizes: Pick<DisplaySizes, 'date' | 'time'>,
) {
  clearPanel(context)
  const size = pixels.date[sizes.date]
  font(context, size)
  const header = track ? fitTrack(context, track, context.canvas.width - 8) : date
  text(context, header, topRow, size, '#cecece')
  text(context, time, bottomRows[sizes.time], pixels.time[sizes.time], '#ffffff')
}

export function paintSteps(
  context: CanvasRenderingContext2D, label: string, isStale: boolean,
  sizes: Pick<DisplaySizes, 'stepIcon' | 'steps'>,
) {
  clearPanel(context)
  const brightness = isStale ? '#818181' : '#e6e6e6'
  const size = pixels.stepIcon[sizes.stepIcon]
  paintFootprints(context, context.canvas.width / 2, topRow, size, brightness)
  text(context, label, bottomRows[sizes.steps], pixels.steps[sizes.steps], brightness)
}

function paintFootprints(context: CanvasRenderingContext2D, x: number, y: number, size: number, brightness: string) {
  context.save()
  context.translate(x, y)
  context.scale(size / 32, size / 32)
  context.fillStyle = brightness
  context.beginPath()
  context.ellipse(-6, 3, 4.5, 7.5, -.25, 0, 2 * Math.PI)
  context.ellipse(6, -3, 4.5, 7.5, .25, 0, 2 * Math.PI)
  context.fill()
  context.restore()
}

export function paintPulse(
  context: CanvasRenderingContext2D, pulseLabel: string, stepsLabel: string | undefined, staleSteps: boolean,
  sizes: Pick<DisplaySizes, 'stepIcon' | 'steps'>,
) {
  clearPanel(context)
  const iconSize = pixels.stepIcon[sizes.stepIcon]
  const textSize = pixels.steps[sizes.steps]
  const together = stepsLabel !== undefined
  const heartY = together ? bottomRows[sizes.steps] : topRow
  const heartX = together ? 15 : context.canvas.width / 2
  if (together) {
    const brightness = staleSteps ? '#818181' : '#e6e6e6'
    paintFootprints(context, 15, topRow, Math.min(iconSize, 23), brightness)
    font(context, textSize)
    context.fillStyle = brightness
    context.fillText(stepsLabel, 66, topRow, 78)
  }
  context.save()
  context.translate(heartX, heartY)
  const scale = (together ? Math.min(iconSize, 23) : iconSize) / 32
  context.scale(scale, scale)
  context.fillStyle = '#e6e6e6'
  context.beginPath()
  context.moveTo(0, 11)
  context.bezierCurveTo(-3, 8, -13, 1, -13, -5)
  context.bezierCurveTo(-13, -12, -4, -15, 0, -8)
  context.bezierCurveTo(4, -15, 13, -12, 13, -5)
  context.bezierCurveTo(13, 1, 3, 8, 0, 11)
  context.fill()
  context.restore()
  const label = pulseLabel + ' bpm'
  if (together) {
    font(context, Math.min(textSize, 21))
    context.fillStyle = '#e6e6e6'
    context.fillText(label, 66, heartY, 78)
  } else {
    text(context, label, bottomRows[sizes.steps], textSize)
  }
}
