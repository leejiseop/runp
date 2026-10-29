/**
 * 공유 이미지 만들기 (전체 화면 — 헤더·하단 탭 없음)
 * 주소: /runs/share
 *
 * [이 화면에 오는 길]
 * 러닝 기록 화면(CourseGpsResultPage)의 [이미지 생성하기]
 * -> navigate(PATHS.RUN_SHARE, { state: { run } }) 로 기록을 넘겨받아요
 *    run: { courseName(없으면 null), endedAt(ISO), distanceKm, elapsedSec, points: [{ lat, lng }] }
 *    (화면 이동 state는 새로고침해도 남아 있어요. 주소로 바로 들어오면 run이 없어서 홈으로)
 *
 * [모드]
 * - 기본: 러닝이 끝난 시각에 맞춘 그라데이션 카드 (새벽·낮·노을·밤)
 * - 내 사진: 고른 사진은 고정, 그 위의 스티커만 끌기·두 손가락 크기·회전 (useStickerGesture)
 * - 스티커: 투명 배경 PNG → 인스타 스토리 편집 화면 등에 직접 붙여넣기
 *
 * 저장할 이미지 파일(Blob)은 미리 만들어 둬요.
 * iOS Safari는 버튼을 누른 "그 순간"에만 공유·복사를 허락해서, 누른 뒤에 만들기 시작하면 공유 창이 안 떠요.
 */

import { useEffect, useMemo, useRef, useState } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { Button, Tabs } from '@/components/common'
import Icon from '@/components/icons/Icon'
import SubHeader from '@/components/layout/SubHeader'
import { PATHS } from '@/constants/navigation'
import useStickerGesture, { toStickerStyle } from '@/hooks/useStickerGesture'
import { formatDotDate } from '@/utils/format'
import {
  CARD_SIZE,
  canvasToBlob,
  composePhotoImage,
  drawGradientCard,
  drawSticker,
  loadPhotoBackground,
  prepareShareAssets,
} from '@/utils/runShareImage'
import styles from './RunSharePage.module.css'

const MODES = [
  { value: 'gradient', label: '기본' },
  { value: 'photo', label: '내 사진' },
  { value: 'sticker', label: '스티커' },
]

const HINTS = {
  gradient: '러닝이 끝난 시각에 맞춰 배경색이 바뀌어요.',
  photo: '스티커를 끌어서 옮기고, 두 손가락으로 크기와 각도를 바꿔요. (PC: 휠로 크기, Shift+휠로 회전)',
  sticker: '배경이 투명한 이미지예요. [이미지 복사] 후 인스타그램 스토리 편집 화면에 붙여넣어 보세요. 갤러리에서는 배경이 비어 보일 수 있어요.',
}

// 사진 위 스티커 처음 위치: 가운데, 원래 크기, 회전 없음
const DEFAULT_TRANSFORM = { x: CARD_SIZE.width / 2, y: CARD_SIZE.height / 2, scale: 1, rotation: 0 }

// 클립보드에 이미지를 넣을 수 있는 브라우저인지 (안 되면 [이미지 복사] 버튼을 숨겨요)
const canCopyImage = typeof ClipboardItem !== 'undefined' && Boolean(navigator.clipboard?.write)

/** 미리 그려 둔 캔버스를 그대로 화면에 붙여요 (다시 그리지 않음) */
function CanvasView({ canvas, className }) {
  const ref = useRef(null)
  useEffect(() => {
    ref.current.replaceChildren(...(canvas ? [canvas] : []))
  }, [canvas])
  return <div ref={ref} className={className} />
}

export default function RunSharePage() {
  const run = useLocation().state?.run

  const [mode, setMode] = useState('gradient')
  const [assets, setAssets] = useState(null) // { logo } — 로고·폰트가 준비되면 채워져요
  const [stickerTone, setStickerTone] = useState('light') // 스티커 글자색 light(흰색) | dark(남색)
  const [photo, setPhoto] = useState(null) // 고른 사진을 카드 크기로 잘라 둔 캔버스
  const [transform, setTransform] = useState(DEFAULT_TRANSFORM) // 사진 위 스티커 위치 (손을 뗐을 때만 바뀜)
  const [exported, setExported] = useState(null) // { source, blob } — 저장·공유할 이미지 파일
  const [message, setMessage] = useState(null) // 버튼 아래 안내 문구

  const fileInputRef = useRef(null)
  const stageRef = useRef(null)
  const stickerRef = useRef(null)

  // 로고·폰트 준비 (한 번)
  useEffect(() => {
    if (!run) return
    let ignore = false
    prepareShareAssets(run)
      .then((loaded) => !ignore && setAssets(loaded))
      .catch(() => !ignore && setMessage('이미지를 준비하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    return () => {
      ignore = true
    }
  }, [run])

  // 미리 그려 두기: 기본 카드, 스티커 (글자색이 바뀔 때만 다시)
  const card = useMemo(() => assets && drawGradientCard(run, assets.logo), [assets, run])
  const sticker = useMemo(() => assets && drawSticker(run, assets.logo, stickerTone), [assets, run, stickerTone])

  useStickerGesture({ stageRef, stickerRef, value: transform, onCommit: setTransform, enabled: mode === 'photo' && Boolean(photo) })

  // 지금 모드에서 저장할 캔버스 (사진 모드는 스티커를 다 옮긴 뒤에만 다시 합성)
  const exportSource = useMemo(() => {
    if (mode === 'gradient') return card && { canvas: card, type: 'image/jpeg' }
    if (mode === 'sticker') return sticker && { canvas: sticker, type: 'image/png' }
    return photo && sticker && { canvas: composePhotoImage(photo, sticker, transform), type: 'image/jpeg' }
  }, [mode, card, sticker, photo, transform])

  // 저장할 파일 미리 만들기 → exported. 만드는 중엔 이전 파일을 쓰지 않도록 source로 짝을 맞춰요
  useEffect(() => {
    if (!exportSource) return
    let ignore = false
    canvasToBlob(exportSource.canvas, exportSource.type)
      .then((blob) => !ignore && setExported({ source: exportSource, blob }))
      .catch(() => !ignore && setMessage('이미지를 만들지 못했어요. 다시 시도해 주세요.'))
    return () => {
      ignore = true
    }
  }, [exportSource])

  if (!run) return <Navigate to={PATHS.HOME} replace />

  const blob = exported?.source === exportSource ? exported.blob : null
  const fileName = `runp-${formatDotDate(run.endedAt).replaceAll('.', '')}-${mode}.${blob?.type === 'image/png' ? 'png' : 'jpg'}`

  const handleModeChange = (value) => {
    setMode(value)
    setMessage(null)
  }

  const handlePhotoChange = async (event) => {
    const file = event.target.files?.[0]
    event.target.value = '' // 같은 사진을 다시 골라도 onChange가 오도록
    if (!file) return
    try {
      setPhoto(await loadPhotoBackground(file))
      setMessage(null)
    } catch {
      setMessage('사진을 불러오지 못했어요. 다른 사진을 골라 주세요.')
    }
  }

  const handleDownload = () => {
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = fileName
    link.click()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
    setMessage('이미지를 저장했어요.')
  }

  // 휴대폰 공유 창 (인스타그램·카카오톡 등). 지원하지 않는 브라우저면 저장으로 대신해요
  const handleShare = async () => {
    const file = new File([blob], fileName, { type: blob.type })
    if (!navigator.canShare?.({ files: [file] })) {
      handleDownload()
      setMessage('이 브라우저는 바로 공유를 지원하지 않아서 이미지로 저장했어요.')
      return
    }
    try {
      await navigator.share({ files: [file] })
    } catch (error) {
      if (error.name !== 'AbortError') setMessage('공유하지 못했어요. [저장]으로 저장한 뒤 올려 주세요.') // AbortError = 사용자가 공유 창을 닫음
    }
  }

  const handleCopy = async () => {
    try {
      await navigator.clipboard.write([new ClipboardItem({ [blob.type]: blob })])
      setMessage('복사했어요. 인스타그램 스토리 편집 화면에서 붙여넣어 보세요.')
    } catch {
      setMessage('복사하지 못했어요. [저장]으로 저장해 주세요.')
    }
  }

  const toggleTone = () => setStickerTone((tone) => (tone === 'light' ? 'dark' : 'light'))
  const toneButton = (
    <Button variant="outline" size="sm" onClick={toggleTone}>
      {stickerTone === 'light' ? '남색 글자로' : '흰색 글자로'}
    </Button>
  )

  return (
    <div className={styles.page}>
      <SubHeader title="공유 이미지 만들기" right={null} />
      <Tabs items={MODES} value={mode} onChange={handleModeChange} ariaLabel="이미지 종류" />

      <div className={styles.preview}>
        {mode === 'gradient' && <CanvasView canvas={card} className={styles.card} />}

        {mode === 'sticker' && <CanvasView canvas={sticker} className={styles.transparent} />}

        {mode === 'photo' &&
          (photo ? (
            <div ref={stageRef} className={styles.stage}>
              <CanvasView canvas={photo} className={styles.card} />
              <div ref={stickerRef} className={styles.stickerLayer} style={toStickerStyle(transform)}>
                <CanvasView canvas={sticker} className={styles.card} />
              </div>
            </div>
          ) : (
            <button type="button" className={styles.pickPhoto} onClick={() => fileInputRef.current.click()}>
              <Icon name="camera" size={32} />
              <strong>사진 고르기</strong>
              <span>고른 사진 위에 기록 스티커를 올려요</span>
            </button>
          ))}

        {!assets && <p className={styles.loading}>이미지를 준비하고 있어요...</p>}
      </div>
      <input ref={fileInputRef} type="file" accept="image/*" hidden onChange={handlePhotoChange} />

      {/* 모드별 조절 버튼 */}
      {mode === 'photo' && photo && (
        <div className={styles.controls}>
          <Button variant="outline" size="sm" leftIcon="camera" onClick={() => fileInputRef.current.click()}>
            사진 바꾸기
          </Button>
          {toneButton}
          <Button variant="outline" size="sm" leftIcon="undo" onClick={() => setTransform(DEFAULT_TRANSFORM)}>
            처음 위치로
          </Button>
        </div>
      )}
      {mode === 'sticker' && <div className={styles.controls}>{toneButton}</div>}

      <p className={styles.hint}>{HINTS[mode]}</p>

      <div className={styles.actions}>
        <Button variant="outline" size="lg" fullWidth leftIcon="download" onClick={handleDownload} disabled={!blob}>
          저장
        </Button>
        {mode === 'sticker' ? (
          canCopyImage && (
            <Button size="lg" fullWidth leftIcon="copy" onClick={handleCopy} disabled={!blob}>
              이미지 복사
            </Button>
          )
        ) : (
          <Button size="lg" fullWidth leftIcon="share" onClick={handleShare} disabled={!blob}>
            공유하기
          </Button>
        )}
      </div>
      {message && (
        <p className={styles.message} role="status">
          {message}
        </p>
      )}
    </div>
  )
}
