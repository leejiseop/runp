import logoImage from '@/assets/logo.png'
import { formatDotDateWithDay, formatElapsed, formatPace } from '@/utils/format'
import { projectToBox } from '@/utils/geo'

/**
 * 러닝 기록 공유 이미지 (SNS 업로드용) — Canvas 2D로 직접 그려요.
 * - 기본 카드: 러닝이 끝난 시각에 맞춘 그라데이션 + 큰 경로 (drawGradientCard)
 * - 스티커: 투명 배경 (drawSticker) → 그대로 PNG로 저장하거나, 내 사진 위에 올려 합성 (composePhotoImage)
 * DOM 캡처 대신 직접 그리는 이유: 카카오 지도 타일은 다른 출처라 캔버스에 넣으면 저장이 막히고, 기기마다 결과가 달라져요.
 *
 * run: { courseName(없으면 null), endedAt(ISO), distanceKm, elapsedSec, points: [{ lat, lng }] }
 */

export const CARD_SIZE = { width: 1080, height: 1920 } // 9:16 (인스타·카톡 스토리 비율)
// 스토리 화면은 위(프로필·진행 막대)와 아래(답장 칸)를 앱 UI가 가려서, 글자·경로는 이 안쪽에만 둬요
const STORY_SAFE_TOP = 220
const STORY_SAFE_BOTTOM = 280
export const STICKER_SIZE = { width: 900, height: 1180 } // 스티커 설계 크기 (아래 그리기 좌표의 기준)
export const STICKER_BASE_WIDTH = 560 // 사진 위 스티커의 기본 너비 (카드 기준 px, 배율 1일 때)
const STICKER_PIXEL_RATIO = 1.2 // 실제 픽셀 = 설계 크기 × 1.2 → 사진 위에서 2배로 키워도 덜 흐려요

// 이미지 안에서만 쓰는 색이라 tokens.css 대신 여기 둬요 (위 → 아래 그라데이션 5단계)
const TIME_OF_DAY = {
  // 새벽: 밝아지는 하늘 — 차갑고 옅은 파스텔 (파랑·라벤더·연분홍·옅은 금색), 해는 동쪽(왼쪽)
  sunrise: { label: 'SUNRISE RUN', stops: ['#3a4f8f', '#7f9fd6', '#c7b8e0', '#f7c6c0', '#ffe6c2'], glow: [0.1, 0.95, '255,250,225'], accent: '#fff6d8' },
  day: { label: 'DAY RUN', stops: ['#123a9e', '#1f5fd0', '#3a86e6', '#6aaef0', '#a9d6f7'], glow: [0.82, 0.06, '255,255,255'], accent: '#dcefff' },
  // 노을: 위쪽부터 따뜻한 색이 넓게, 기록 칸 바로 위에 지는 해 (sun: 가운데 x·y 비율, 반지름 px)
  sunset: {
    label: 'SUNSET RUN',
    stops: ['#2a2350', '#7b3f7a', '#e46f5a', '#ffa04a', '#ffd27a'],
    glow: [0.78, 0.72, '255,190,100'],
    accent: '#ffd7a0',
    sun: [0.78, 0.72, 82],
  },
  night: { label: 'NIGHT RUN', stops: ['#05081a', '#0b1230', '#151f52', '#222c70', '#343b88'], glow: [0.5, 1, '110,130,255'], accent: '#c9d2ff', stars: true },
}
const STOP_OFFSETS = [0, 0.32, 0.6, 0.82, 1]

/** 끝난 시각 → 시간대 (새벽 5~8시 · 낮 8~17시 · 노을 17~20시 · 밤) */
export const getTimeOfDay = (iso) => {
  const hour = new Date(iso).getHours()
  if (hour >= 5 && hour < 8) return 'sunrise'
  if (hour >= 8 && hour < 17) return 'day'
  if (hour >= 17 && hour < 20) return 'sunset'
  return 'night'
}

// ---------- 준비 ----------

const readToken = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim()

let fontFamily = null
const setFont = (ctx, size, weight = 700) => {
  fontFamily ??= readToken('--font-family') || 'sans-serif'
  ctx.font = `${weight} ${size}px ${fontFamily}`
}

const loadImage = (src) =>
  new Promise((resolve, reject) => {
    const image = new Image()
    image.onload = () => resolve(image)
    image.onerror = reject
    image.src = src
  })

/**
 * 그리기 전에 로고와 폰트를 준비해요.
 * Pretendard는 쓰는 글자만 그때그때 내려받는 방식(dynamic subset)이라, 그릴 글자를 미리 불러와야 기본 글꼴로 안 그려져요.
 */
export const prepareShareAssets = async (run) => {
  const text = `0123456789.:'"/km 거리시간페이스평균 ${run.courseName ?? ''} ${formatDotDateWithDay(run.endedAt)} ${Object.values(TIME_OF_DAY).map((t) => t.label).join(' ')} ·`
  setFont(document.createElement('canvas').getContext('2d'), 40) // fontFamily 읽어 두기
  const fonts = Promise.all([500, 600, 700, 800, 900].map((weight) => document.fonts.load(`${weight} 40px ${fontFamily}`, text))).catch(
    () => null, // 폰트를 못 받아도 기본 글꼴로 그려요
  )
  const [logo] = await Promise.all([loadImage(logoImage), fonts])
  return { logo }
}

/**
 * 고른 사진 → 카드 크기(1080×1920)로 가운데를 잘라 그린 캔버스
 * 휴대폰 원본(수천만 화소)을 그대로 들고 있으면 iOS에서 메모리가 부족해서, 처음에 한 번 줄여 둬요.
 * imageOrientation: 'from-image' → 세로로 찍은 사진이 눕지 않게 (EXIF 회전 정보 반영)
 */
export const loadPhotoBackground = async (file) => {
  let source
  try {
    source = await createImageBitmap(file, { imageOrientation: 'from-image' })
  } catch {
    // createImageBitmap을 못 쓰는 브라우저
    const url = URL.createObjectURL(file)
    try {
      source = await loadImage(url)
    } finally {
      URL.revokeObjectURL(url)
    }
  }
  const { width, height } = CARD_SIZE
  const [canvas, ctx] = createCanvas(width, height)
  const sourceWidth = source.width
  const sourceHeight = source.height
  const scale = Math.max(width / sourceWidth, height / sourceHeight)
  const cropWidth = width / scale
  const cropHeight = height / scale
  ctx.imageSmoothingQuality = 'high'
  ctx.drawImage(source, (sourceWidth - cropWidth) / 2, (sourceHeight - cropHeight) / 2, cropWidth, cropHeight, 0, 0, width, height)
  source.close?.()
  return canvas
}

/** 캔버스 → 이미지 파일 데이터. 투명 스티커는 PNG, 나머지는 용량이 작은 JPEG */
export const canvasToBlob = (canvas, type) =>
  new Promise((resolve, reject) => canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('toBlob failed'))), type, 0.92))

// ---------- 그리기 도구 ----------

function createCanvas(width, height) {
  const canvas = document.createElement('canvas')
  canvas.width = width
  canvas.height = height
  return [canvas, canvas.getContext('2d')]
}

/** 로고(남색·파랑)를 한 가지 색으로 칠한 복사본 — 어두운 사진·그라데이션 위에는 흰 로고가 필요해요 */
function tintLogo(logo, color) {
  const [canvas, ctx] = createCanvas(logo.naturalWidth, logo.naturalHeight)
  ctx.drawImage(logo, 0, 0)
  ctx.globalCompositeOperation = 'source-in' // 로고 모양(투명도)은 그대로, 색만 바꿈
  ctx.fillStyle = color
  ctx.fillRect(0, 0, canvas.width, canvas.height)
  return canvas
}

function drawLogo(ctx, logo, x, y, height) {
  const width = (logo.width / logo.height) * height
  ctx.drawImage(logo, x, y, width, height)
  return width
}

/** shadow: { color, blur } 또는 null(그림자 없음) */
function setShadow(ctx, shadow) {
  ctx.shadowColor = shadow ? shadow.color : 'transparent'
  ctx.shadowBlur = shadow ? shadow.blur : 0
  ctx.shadowOffsetY = shadow ? 2 : 0
}

const getStats = ({ distanceKm, elapsedSec }) => ({
  distance: distanceKm.toFixed(2),
  time: formatElapsed(elapsedSec),
  // 50m도 안 달렸으면 페이스 값이 너무 튀어서 표시하지 않아요 (러닝 진행 화면과 같은 규칙)
  pace: distanceKm >= 0.05 ? formatPace(Math.round(elapsedSec / distanceKm)) : `-'--"`,
})

const formatClock = (iso) => {
  const d = new Date(iso)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

/** 경로를 (x, y, width, height) 칸 안에 맞춰 그리고, 출발(파랑)·도착(빨강) 점을 찍어요 */
function drawRoute(ctx, points, { x, y, width, height }, { color, lineWidth, glow, padding }) {
  if (points.length < 2) return
  const box = projectToBox(points, width, height, padding).map((p) => ({ x: p.x + x, y: p.y + y }))
  ctx.save()
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'
  ctx.beginPath()
  box.forEach((p, i) => (i === 0 ? ctx.moveTo(p.x, p.y) : ctx.lineTo(p.x, p.y)))
  setShadow(ctx, glow)
  ctx.strokeStyle = color
  ctx.lineWidth = lineWidth
  ctx.stroke()

  const dot = (p, fill) => {
    ctx.fillStyle = '#fff'
    ctx.beginPath()
    ctx.arc(p.x, p.y, lineWidth * 1.3, 0, Math.PI * 2)
    ctx.fill()
    ctx.fillStyle = fill
    ctx.beginPath()
    ctx.arc(p.x, p.y, lineWidth * 0.7, 0, Math.PI * 2)
    ctx.fill()
  }
  setShadow(ctx, { color: 'rgba(0,0,0,0.3)', blur: 8 })
  dot(box[0], readToken('--color-primary'))
  dot(box[box.length - 1], readToken('--color-danger'))
  ctx.restore()
}

// 아이콘: (cx, cy) 가운데, 크기 s
function iconRoute(ctx, cx, cy, s) {
  ctx.beginPath()
  ctx.moveTo(cx - s * 0.32, cy + s * 0.32)
  ctx.bezierCurveTo(cx + s * 0.4, cy + s * 0.32, cx - s * 0.4, cy - s * 0.32, cx + s * 0.32, cy - s * 0.32)
  ctx.stroke()
  ctx.beginPath()
  ctx.arc(cx - s * 0.36, cy + s * 0.32, s * 0.1, 0, Math.PI * 2)
  ctx.arc(cx + s * 0.36, cy - s * 0.32, s * 0.1, 0, Math.PI * 2)
  ctx.fill()
}

function iconClock(ctx, cx, cy, s) {
  ctx.beginPath()
  ctx.arc(cx, cy + s * 0.05, s * 0.38, 0, Math.PI * 2)
  ctx.stroke()
  ctx.beginPath()
  ctx.moveTo(cx, cy + s * 0.05)
  ctx.lineTo(cx, cy - s * 0.16)
  ctx.moveTo(cx, cy + s * 0.05)
  ctx.lineTo(cx + s * 0.14, cy + s * 0.12)
  ctx.moveTo(cx - s * 0.1, cy - s * 0.45)
  ctx.lineTo(cx + s * 0.1, cy - s * 0.45)
  ctx.stroke()
}

function iconGauge(ctx, cx, cy, s) {
  ctx.beginPath()
  ctx.arc(cx, cy + s * 0.12, s * 0.4, Math.PI * 0.8, Math.PI * 2.2)
  ctx.moveTo(cx, cy + s * 0.12)
  ctx.lineTo(cx + s * 0.2, cy - s * 0.1)
  ctx.stroke()
  ctx.beginPath()
  ctx.arc(cx, cy + s * 0.12, s * 0.07, 0, Math.PI * 2)
  ctx.fill()
}

function iconPin(ctx, cx, cy, s) {
  ctx.beginPath()
  ctx.arc(cx, cy - s * 0.12, s * 0.32, Math.PI * 0.85, Math.PI * 2.15)
  ctx.lineTo(cx, cy + s * 0.48)
  ctx.closePath()
  ctx.moveTo(cx + s * 0.12, cy - s * 0.12)
  ctx.arc(cx, cy - s * 0.12, s * 0.12, 0, Math.PI * 2) // 가운데 구멍
  ctx.fill('evenodd')
}

/** 오른쪽 위: 날짜 + (코스 이름) */
function drawMeta(ctx, run, right, top) {
  ctx.save()
  ctx.fillStyle = '#fff'
  ctx.textAlign = 'right'
  ctx.textBaseline = 'top'
  setFont(ctx, 32, 500)
  ctx.fillText(formatDotDateWithDay(run.endedAt), right, top)
  if (run.courseName) {
    const courseTop = top + 48
    setFont(ctx, 32, 700)
    const courseName = truncateText(ctx, run.courseName, 560) // 왼쪽 로고와 겹치지 않게
    ctx.fillText(courseName, right, courseTop)
    iconPin(ctx, right - ctx.measureText(courseName).width - 20, courseTop + 16, 32)
  }
  ctx.restore()
}

/** 글자가 maxWidth보다 길면 뒤를 잘라 "…"를 붙여요 (지금 설정된 글꼴 기준) */
function truncateText(ctx, text, maxWidth) {
  if (ctx.measureText(text).width <= maxWidth) return text
  let end = text.length
  while (end > 0 && ctx.measureText(`${text.slice(0, end)}…`).width > maxWidth) end--
  return `${text.slice(0, end).trimEnd()}…`
}

/** 거리 / 시간 / 페이스 3칸 (아이콘 + 큰 숫자 + 라벨, 칸 사이 구분선) */
function drawStatsRow(ctx, run, x0, x1, top) {
  const stats = getStats(run)
  const items = [
    { icon: iconRoute, value: stats.distance, unit: 'km', label: '거리' },
    { icon: iconClock, value: stats.time, unit: '', label: '시간' },
    { icon: iconGauge, value: stats.pace, unit: '/km', label: '페이스' },
  ]
  const columnWidth = (x1 - x0) / 3

  ctx.save()
  // 한 칸의 너비 (아이콘 + 숫자 + 단위)
  const measure = (item, valueSize, iconSize, unitSize) => {
    setFont(ctx, valueSize, 800)
    ctx.letterSpacing = '-1px'
    const valueWidth = ctx.measureText(item.value).width
    ctx.letterSpacing = '0px'
    setFont(ctx, unitSize, 600)
    const unitWidth = item.unit ? ctx.measureText(item.unit).width + 6 : 0
    return { valueWidth, total: iconSize + 16 + valueWidth + unitWidth }
  }
  // "21.10km · 2:05:33"처럼 값이 길면 세 칸을 같은 비율로 줄여서 칸 안에 맞춰요
  const fit = Math.min(1, (columnWidth - 24) / Math.max(...items.map((item) => measure(item, 70, 50, 30).total)))
  const valueSize = 70 * fit
  const iconSize = 50 * fit
  const unitSize = 30 * fit
  const baseline = top + 70 * 0.82

  ctx.fillStyle = '#fff'
  ctx.strokeStyle = '#fff'
  ctx.lineWidth = iconSize * 0.1
  ctx.lineCap = 'round'
  items.forEach((item, i) => {
    const { valueWidth, total } = measure(item, valueSize, iconSize, unitSize)
    const left = x0 + columnWidth * i + (columnWidth - total) / 2
    const valueX = left + iconSize + 16

    item.icon(ctx, left + iconSize / 2, baseline - valueSize * 0.36, iconSize)
    setFont(ctx, valueSize, 800)
    ctx.letterSpacing = '-1px'
    ctx.fillText(item.value, valueX, baseline)
    ctx.letterSpacing = '0px'
    if (item.unit) {
      setFont(ctx, unitSize, 600)
      ctx.fillText(item.unit, valueX + valueWidth + 6, baseline)
    }
    setFont(ctx, 26, 500)
    ctx.globalAlpha = 0.85
    ctx.fillText(item.label, valueX, baseline + 44)
    ctx.globalAlpha = 1
    if (i > 0) {
      ctx.fillStyle = 'rgba(255,255,255,0.45)'
      ctx.fillRect(x0 + columnWidth * i, top + 4, 2, 122)
      ctx.fillStyle = '#fff'
    }
  })
  ctx.restore()
}

// ---------- 기본: 시간대 그라데이션 카드 ----------

/** 기본 카드 1080×1920: 로고·시간대·날짜 / 가운데 큰 경로 / 아래 기록 3칸 (스토리 안전 영역 안) */
export function drawGradientCard(run, logo) {
  const { width: W, height: H } = CARD_SIZE
  const [canvas, ctx] = createCanvas(W, H)
  const theme = TIME_OF_DAY[getTimeOfDay(run.endedAt)]

  const background = ctx.createLinearGradient(0, 0, 0, H)
  theme.stops.forEach((color, i) => background.addColorStop(STOP_OFFSETS[i], color))
  ctx.fillStyle = background
  ctx.fillRect(0, 0, W, H)

  // 해·달빛
  const [glowX, glowY, glowRgb] = theme.glow
  const glow = ctx.createRadialGradient(W * glowX, H * glowY, 0, W * glowX, H * glowY, 560)
  glow.addColorStop(0, `rgba(${glowRgb},0.7)`)
  glow.addColorStop(1, `rgba(${glowRgb},0)`)
  ctx.fillStyle = glow
  ctx.fillRect(0, 0, W, H)

  // 노을: 지는 해 (주변 빛 번짐 + 해)
  if (theme.sun) {
    const [sunX, sunY, radius] = theme.sun
    const cx = W * sunX
    const cy = H * sunY
    const halo = ctx.createRadialGradient(cx, cy, radius * 0.8, cx, cy, radius * 3)
    halo.addColorStop(0, 'rgba(255,220,150,0.55)')
    halo.addColorStop(1, 'rgba(255,220,150,0)')
    ctx.fillStyle = halo
    ctx.fillRect(0, 0, W, H)
    const disk = ctx.createRadialGradient(cx, cy - 20, 0, cx, cy, radius)
    disk.addColorStop(0, '#fff7da')
    disk.addColorStop(1, '#ffc46a')
    ctx.fillStyle = disk
    ctx.beginPath()
    ctx.arc(cx, cy, radius, 0, Math.PI * 2)
    ctx.fill()
  }

  // 밤: 별 (매번 같은 자리에 찍히도록 고정된 계산식)
  if (theme.stars) {
    ctx.fillStyle = '#fff'
    for (let i = 0; i < 70; i++) {
      ctx.globalAlpha = 0.25 + ((i * 37) % 10) / 16
      ctx.beginPath()
      ctx.arc((i * 397) % W, ((i * 211) % (H * 0.7)) + 20, 1 + ((i * 13) % 3), 0, Math.PI * 2)
      ctx.fill()
    }
    ctx.globalAlpha = 1
  }

  drawLogo(ctx, tintLogo(logo, '#fff'), 72, STORY_SAFE_TOP, 84)

  // 시간대 칩: "SUNSET RUN · 18:42"
  ctx.save()
  setFont(ctx, 26, 700)
  ctx.letterSpacing = '2px'
  const chip = `${theme.label} · ${formatClock(run.endedAt)}`
  ctx.fillStyle = 'rgba(255,255,255,0.16)'
  ctx.beginPath()
  ctx.roundRect(72, STORY_SAFE_TOP + 112, ctx.measureText(chip).width + 44, 52, 26)
  ctx.fill()
  ctx.fillStyle = theme.accent
  ctx.textBaseline = 'middle'
  ctx.fillText(chip, 94, STORY_SAFE_TOP + 139)
  ctx.restore()

  drawMeta(ctx, run, W - 72, STORY_SAFE_TOP + 12)
  drawRoute(ctx, run.points, { x: 90, y: STORY_SAFE_TOP + 250, width: 900, height: H - STORY_SAFE_TOP - STORY_SAFE_BOTTOM - 520 }, {
    color: '#fff',
    lineWidth: 14,
    glow: { color: 'rgba(255,255,255,0.75)', blur: 36 },
    padding: 40,
  })

  ctx.fillStyle = 'rgba(10,16,48,0.3)'
  ctx.beginPath()
  ctx.roundRect(56, H - STORY_SAFE_BOTTOM - 200, W - 112, 200, 36)
  ctx.fill()
  drawStatsRow(ctx, run, 56, W - 56, H - STORY_SAFE_BOTTOM - 162)
  return canvas
}

// ---------- 스티커 (투명 배경) ----------

const STICKER_TONES = {
  light: { color: '#fff', shadow: { color: 'rgba(0,0,0,0.4)', blur: 18 } }, // 흰 글자 + 어두운 그림자
  dark: { color: null, shadow: { color: 'rgba(255,255,255,0.55)', blur: 18 } }, // 남색 글자 + 밝은 그림자 (밝은 사진용)
}

/** 스티커: 로고 / 큰 거리 / 시간·페이스 / 경로 / 날짜·코스. tone: light | dark */
export function drawSticker(run, logo, tone = 'light') {
  const { width: W, height: H } = STICKER_SIZE
  const [canvas, ctx] = createCanvas(W * STICKER_PIXEL_RATIO, H * STICKER_PIXEL_RATIO)
  ctx.scale(STICKER_PIXEL_RATIO, STICKER_PIXEL_RATIO) // 아래 좌표는 설계 크기(900×1180) 기준
  const { shadow } = STICKER_TONES[tone]
  const color = STICKER_TONES[tone].color ?? readToken('--color-navy')
  const stats = getStats(run)

  setShadow(ctx, shadow)
  const logoHeight = 70
  const logoWidth = (logo.naturalWidth / logo.naturalHeight) * logoHeight
  drawLogo(ctx, tintLogo(logo, color), (W - logoWidth) / 2, 30, logoHeight)

  // 큰 거리 "5.21 km" (가운데 정렬)
  ctx.fillStyle = color
  ctx.textBaseline = 'alphabetic'
  setFont(ctx, 230, 900)
  ctx.letterSpacing = '-6px'
  const distanceWidth = ctx.measureText(stats.distance).width
  setFont(ctx, 120, 800)
  ctx.letterSpacing = '0px'
  const left = (W - distanceWidth - ctx.measureText('km').width - 16) / 2
  setFont(ctx, 230, 900)
  ctx.letterSpacing = '-6px'
  ctx.fillText(stats.distance, left, 330)
  setFont(ctx, 120, 800)
  ctx.letterSpacing = '0px'
  ctx.fillText('km', left + distanceWidth + 16, 330)

  // 시간 | 평균 페이스
  ctx.textAlign = 'center'
  ;[
    { value: stats.time, label: '시간', x: W / 2 - 190 },
    { value: `${stats.pace}/km`, label: '평균 페이스', x: W / 2 + 190 },
  ].forEach(({ value, label, x }) => {
    setFont(ctx, 72, 800)
    ctx.fillText(value, x, 450)
    setFont(ctx, 28, 500)
    ctx.globalAlpha = 0.9
    ctx.fillText(label, x, 498)
    ctx.globalAlpha = 1
  })
  ctx.globalAlpha = 0.7
  ctx.fillRect(W / 2 - 1, 392, 3, 112)
  ctx.globalAlpha = 1

  drawRoute(ctx, run.points, { x: 80, y: 540, width: W - 160, height: 470 }, { color, lineWidth: 13, glow: shadow, padding: 30 })

  setShadow(ctx, shadow)
  setFont(ctx, 32, 600)
  const date = formatDotDateWithDay(run.endedAt)
  ctx.fillText(truncateText(ctx, run.courseName ? `${date}  ·  ${run.courseName}` : date, W - 80), W / 2, 1110)
  return canvas
}

/**
 * 내 사진 + 스티커 → 최종 이미지 (1080×1920)
 * transform: { x, y, scale, rotation } — 스티커 가운데 위치(카드 기준 px)·배율·회전(라디안)
 */
export function composePhotoImage(background, sticker, transform) {
  const [canvas, ctx] = createCanvas(CARD_SIZE.width, CARD_SIZE.height)
  ctx.drawImage(background, 0, 0)
  const width = STICKER_BASE_WIDTH
  const height = (width * STICKER_SIZE.height) / STICKER_SIZE.width
  ctx.translate(transform.x, transform.y)
  ctx.rotate(transform.rotation)
  ctx.scale(transform.scale, transform.scale)
  ctx.imageSmoothingQuality = 'high'
  ctx.drawImage(sticker, -width / 2, -height / 2, width, height)
  return canvas
}
