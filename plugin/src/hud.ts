import type { DisplaySizes } from './display-settings'

const viewportWidth = 576
const viewportHeight = 288
const topRow = 17
const bottomRow = 48

export const panels = {
  weather: { containerID: 1, containerName: 'weather', xPosition: 12, yPosition: 12, width: 108, height: 66 },
  clock: { containerID: 2, containerName: 'clock', xPosition: 144, yPosition: 12, width: viewportWidth / 2, height: 66 },
  steps: { containerID: 3, containerName: 'steps', xPosition: 456, yPosition: 12, width: 108, height: 66 },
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
const weatherLabels: Record<WeatherKind, string> = {
  sun: '해', partlyCloudy: '해와 구름', cloud: '구름', fog: '안개', rain: '비', snow: '눈',
}

function weatherKind(code?: number) {
  return weatherKinds.find(kind => code !== undefined && weatherCodes[kind].includes(code))
}

export function weatherLabel(code?: number) {
  const kind = weatherKind(code)
  return kind ? weatherLabels[kind] : '미수신'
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

function clear(context: CanvasRenderingContext2D) {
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

function weatherSymbol(context: CanvasRenderingContext2D, kind: WeatherKind | undefined, size: number) {
  context.save()
  context.translate((context.canvas.width - size) / 2, topRow - size / 2)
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

export function paintWeather(
  context: CanvasRenderingContext2D,
  weather: { temperature: number; code: number } | undefined,
  sizes: Pick<DisplaySizes, 'weatherIcon' | 'temperature'>,
) {
  clear(context)
  weatherSymbol(context, weatherKind(weather?.code), pixels.weatherIcon[sizes.weatherIcon])
  text(context, weather ? `${Math.round(weather.temperature)}°C` : '—°C', bottomRow, pixels.temperature[sizes.temperature])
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

export function paintClock(
  context: CanvasRenderingContext2D, date: string, time: string, track: Track | undefined,
  sizes: Pick<DisplaySizes, 'date' | 'time'>,
) {
  clear(context)
  const size = pixels.date[sizes.date]
  font(context, size)
  const header = track ? fitTrack(context, track, context.canvas.width - 8) : date
  text(context, header, topRow, size, '#cecece')
  text(context, time, bottomRow, pixels.time[sizes.time], '#ffffff')
}

export function paintSteps(
  context: CanvasRenderingContext2D, label: string, isStale: boolean,
  sizes: Pick<DisplaySizes, 'stepIcon' | 'steps'>,
) {
  clear(context)
  const brightness = isStale ? '#818181' : '#e6e6e6'
  const size = pixels.stepIcon[sizes.stepIcon]
  context.save()
  context.translate(context.canvas.width / 2, topRow)
  context.scale(size / 32, size / 32)
  context.fillStyle = brightness
  context.beginPath()
  context.ellipse(-6, 3, 4.5, 7.5, -.25, 0, 2 * Math.PI)
  context.ellipse(6, -3, 4.5, 7.5, .25, 0, 2 * Math.PI)
  context.fill()
  context.restore()
  text(context, label, bottomRow, pixels.steps[sizes.steps], brightness)
}
