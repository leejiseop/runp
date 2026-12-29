import { useEffect, useEffectEvent, useRef, useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { getBlocks, unblock } from '@/api/blocks'
import { getErrorMessage } from '@/api/client'
import { Avatar, Button, Card, EmptyState, Modal, Notice } from '@/components/common'
import Icon from '@/components/icons/Icon'
import SubHeader from '@/components/layout/SubHeader'
import { courseDetailPath, PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import { formatDayTime, formatDotDate } from '@/utils/format'
import styles from './BlockListPage.module.css'

const UNKNOWN_NICKNAME = '알 수 없는 러너' // 모임 밖에서 한 차단이라 닉네임이 없을 때

/** 차단 목록: 마이페이지 [차단 목록 관리]에서 들어와요 (/mypage/blocks) */
export default function BlockListPage() {
  const isLoggedIn = useAuthStore((state) => state.user !== null)

  // 로그인 전에 주소로 바로 들어온 경우
  if (!isLoggedIn) return <Navigate to={PATHS.LOGIN} replace />

  return (
    <>
      <SubHeader title="차단 목록" />
      <div className={styles.notice}>
        <Notice tone="info" title="차단한 러너와 같은 모임에 들어가면 알려드려요">
          닉네임은 모임마다 바뀌어서, 함께 뛴 코스와 날짜로 구분해요.
        </Notice>
      </div>
      <BlockList />
    </>
  )
}

/**
 * 차단 목록 (무한 스크롤) — 후기 목록(ReviewModal)과 같은 방식
 * 화면에 생길 때 첫 페이지를 불러오고, 맨 아래(sentinel)가 보이면 다음 페이지를 이어 붙여요
 */
function BlockList() {
  const [blocks, setBlocks] = useState([])
  const [hasNext, setHasNext] = useState(false)
  const [nextCursor, setNextCursor] = useState(null)
  const [status, setStatus] = useState('loading') // loading | idle | error | loadingMore | moreError
  const [target, setTarget] = useState(null) // 차단 해제를 확인 중인 항목
  const sentinelRef = useRef(null)

  const applyPage = (page, { append }) => {
    setBlocks((prev) => (append ? [...prev, ...page.blocks] : page.blocks))
    setHasNext(page.hasNext)
    setNextCursor(page.nextCursor)
    setStatus('idle')
  }

  // 첫 페이지 (StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요)
  useEffect(() => {
    let ignore = false
    getBlocks()
      .then((page) => !ignore && applyPage(page, { append: false }))
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [])

  const retryFirstPage = () => {
    setStatus('loading')
    getBlocks()
      .then((page) => applyPage(page, { append: false }))
      .catch(() => setStatus('error'))
  }

  const loadMore = () => {
    setStatus('loadingMore')
    getBlocks({ cursor: nextCursor })
      .then((page) => applyPage(page, { append: true }))
      .catch(() => setStatus('moreError'))
  }

  // 불러오는 중이 아닐 때만 맨 아래를 지켜봐요
  const onSentinelVisible = useEffectEvent(loadMore)
  useEffect(() => {
    if (!hasNext || status !== 'idle' || !sentinelRef.current) return
    const observer = new IntersectionObserver(([entry]) => entry.isIntersecting && onSentinelVisible())
    observer.observe(sentinelRef.current)
    return () => observer.disconnect()
  }, [hasNext, status])

  const removeBlock = (blockId) => setBlocks((prev) => prev.filter((block) => block.blockId !== blockId))

  if (status === 'loading') return <p className={styles.status}>차단 목록을 불러오는 중이에요…</p>

  if (status === 'error') {
    return (
      <EmptyState
        icon="users"
        title="차단 목록을 불러오지 못했어요"
        action={
          <Button variant="outline" size="sm" onClick={retryFirstPage}>
            다시 시도
          </Button>
        }
      />
    )
  }

  if (blocks.length === 0) {
    return <EmptyState icon="users" title="차단한 러너가 없어요" description="모임에서 불편했던 러너를 차단하면 여기에 모여요." />
  }

  return (
    <section>
      {/* 다음 페이지가 남아 있으면 지금까지 불러온 수 뒤에 + 를 붙여요 */}
      <p className={styles.count}>
        차단한 러너{' '}
        <strong>
          {blocks.length}
          {hasNext && '+'}
        </strong>
        명
      </p>
      <ul className={styles.list}>
        {blocks.map((block) => (
          <BlockItem key={block.blockId} block={block} onUnblock={() => setTarget(block)} />
        ))}
      </ul>

      {hasNext && <div ref={sentinelRef} className={styles.sentinel} />}
      {status === 'loadingMore' && <p className={styles.status}>더 불러오는 중이에요…</p>}
      {status === 'moreError' && (
        <div className={styles.status}>
          <Button variant="outline" size="sm" onClick={loadMore}>
            다시 불러오기
          </Button>
        </div>
      )}

      <UnblockModal
        block={target}
        onClose={() => setTarget(null)}
        onDone={(blockId) => {
          removeBlock(blockId)
          setTarget(null)
        }}
      />
    </section>
  )
}

/** 차단한 러너 한 명: 당시 닉네임 · 함께 뛴 코스 · 함께 뛴 날 · 차단한 날 · [차단 해제] */
function BlockItem({ block, onUnblock }) {
  const nickname = block.nickname ?? UNKNOWN_NICKNAME

  return (
    <li>
      <Card className={styles.item}>
        <Avatar name={nickname} />
        <div className={styles.body}>
          <p className={styles.nickname}>{nickname}</p>
          {block.courseId ? (
            <Link to={courseDetailPath(block.courseId)} className={styles.course}>
              <Icon name="route" size={14} />
              {block.courseName}
            </Link>
          ) : (
            <p className={styles.courseEmpty}>함께 뛴 모임 정보가 없어요</p>
          )}
          <p className={styles.meta}>
            {block.ranAt && (
              <>
                함께 뛴 날 {formatDayTime(block.ranAt)}
                <span className={styles.dot} aria-hidden="true">
                  ·
                </span>
              </>
            )}
            차단 {formatDotDate(block.blockedAt)}
          </p>
        </div>
        <Button variant="outline" size="sm" onClick={onUnblock} aria-label={`${nickname} 차단 해제`}>
          차단 해제
        </Button>
      </Card>
    </li>
  )
}

/** 차단 해제 확인 → DELETE /api/members/me/blocks/{blockId} */
function UnblockModal({ block, onClose, onDone }) {
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')

  const close = () => {
    setError('')
    onClose()
  }

  const confirm = async () => {
    setSubmitting(true)
    setError('')
    try {
      await unblock(block.blockId)
      onDone(block.blockId)
    } catch (e) {
      // 404: 다른 기기에서 이미 해제한 경우 — 목록에서만 빼요
      if (e.status === 404) onDone(block.blockId)
      else setError(getErrorMessage(e, {}, '차단을 해제하지 못했어요. 다시 시도해 주세요.'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Modal
      open={block !== null}
      onClose={close}
      title="차단을 해제할까요?"
      footer={
        <div className={styles.modalButtons}>
          <Button variant="outline" fullWidth onClick={close} disabled={submitting}>
            취소
          </Button>
          <Button fullWidth onClick={confirm} disabled={submitting}>
            {submitting ? '해제 중…' : '차단 해제'}
          </Button>
        </div>
      }
    >
      {block && (
        <p className={styles.modalText}>
          {block.courseName ? `${block.courseName}에서 함께 뛴 ` : ''}&lsquo;{block.nickname ?? UNKNOWN_NICKNAME}&rsquo; 님과 다시 같은
          모임에서 만날 수 있어요.
        </p>
      )}
      {error && (
        <p className={styles.formError} role="alert">
          {error}
        </p>
      )}
    </Modal>
  )
}
