const viewportWidth = 576
const viewportHeight = 288

export const panels = {
  weather: { containerID: 1, containerName: 'weather', xPosition: 18, yPosition: 12, width: 86, height: 54 },
  clock: { containerID: 2, containerName: 'clock', xPosition: 184, yPosition: 12, width: 208, height: 54 },
  steps: { containerID: 3, containerName: 'steps', xPosition: 458, yPosition: 12, width: 100, height: 54 },
} as const

export type PanelName = keyof typeof panels
export type Track = { title: string; artist?: string }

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
  context.lineWidth = 2
  context.lineCap = 'round'
  context.lineJoin = 'round'
}

function text(context: CanvasRenderingContext2D, label: string, x: number, y: number, size: number, brightness = '#e6e6e6') {
  context.font = `600 ${size}px sans-serif`
  context.fillStyle = brightness
  context.fillText(label, x, y)
}

function weatherSymbol(context: CanvasRenderingContext2D, code: number | undefined) {
  context.strokeStyle = '#e6e6e6'
  context.beginPath()
  if (code === undefined) {
    context.moveTo(2, 12)
    context.lineTo(20, 12)
  } else if (code <= 1) {
    context.arc(11, 11, 4, 0, 2 * Math.PI)
    for (let index = 0; index < 8; index++) {
      const angle = index * Math.PI / 4
      context.moveTo(11 + Math.cos(angle) * 7, 11 + Math.sin(angle) * 7)
      context.lineTo(11 + Math.cos(angle) * 10, 11 + Math.sin(angle) * 10)
    }
  } else if (code === 45 || code === 48) {
    for (const y of [6, 11, 16]) {
      context.moveTo(2, y)
      context.lineTo(21, y)
    }
  } else {
    context.moveTo(5, 16)
    context.bezierCurveTo(-1, 16, 0, 8, 6, 8)
    context.bezierCurveTo(7, 1, 17, 2, 17, 8)
    context.bezierCurveTo(23, 7, 25, 16, 19, 16)
    context.closePath()
    if (code >= 51) {
      const snow = (code >= 71 && code <= 77) || code === 85 || code === 86
      for (const x of [7, 15]) {
        context.moveTo(x, 20)
        context.lineTo(snow ? x : x - 2, snow ? 21 : 24)
      }
    }
  }
  context.stroke()
}

export function paintWeather(context: CanvasRenderingContext2D, weather?: { temperature: number; code: number }) {
  clear(context)
  context.textAlign = 'left'
  weatherSymbol(context, weather?.code)
  text(context, weather ? `${Math.round(weather.temperature)}°C` : '—°C', 0, 46, 19)
}

function fit(context: CanvasRenderingContext2D, label: string, size: number) {
  context.font = `600 ${size}px sans-serif`
  const width = context.canvas.width - 8
  if (context.measureText(label).width <= width) return label
  const glyphs = Array.from(label)
  while (glyphs.length && context.measureText(glyphs.join('') + '…').width > width) glyphs.pop()
  return glyphs.join('') + '…'
}

export function paintClock(context: CanvasRenderingContext2D, date: string, time: string, track?: Track) {
  clear(context)
  context.textAlign = 'center'
  const center = context.canvas.width / 2
  if (track?.artist) {
    text(context, fit(context, track.title, 15), center, 13, 15)
    text(context, fit(context, track.artist, 12), center, 26, 12, '#adadad')
  } else if (track) {
    text(context, fit(context, track.title, 15), center, 19, 15)
  } else {
    text(context, date, center, 19, 16, '#adadad')
  }
  text(context, time, center, 50, 22, '#ffffff')
}

export function paintSteps(context: CanvasRenderingContext2D, label: string, isStale: boolean) {
  clear(context)
  context.textAlign = 'right'
  const edge = context.canvas.width - 1
  context.font = '600 19px sans-serif'
  const icon = edge - context.measureText(label).width - 11
  context.fillStyle = isStale ? '#818181' : '#e6e6e6'
  context.beginPath()
  context.ellipse(icon - 4, 15, 2.5, 4.5, -.25, 0, 2 * Math.PI)
  context.ellipse(icon + 3, 10, 2.5, 4.5, .25, 0, 2 * Math.PI)
  context.fill()
  text(context, label, edge, 20, 19, isStale ? '#818181' : '#e6e6e6')
}
