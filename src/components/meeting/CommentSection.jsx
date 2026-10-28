import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Avatar, Button, Card, Input, SectionHeader } from '@/components/common'
import { getErrorMessage } from '@/api/client'
import { createCrewComment, deleteCrewComment, getCrewComments, updateCrewComment } from '@/api/crewComments'
import { COMMENT_ERROR_MESSAGES, COMMENT_MAX_LENGTH, UNKNOWN_AUTHOR_NAME } from '@/constants/comment'
import { PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import { formatCommentTime, getAvatarInitial } from '@/utils/comment'
import styles from './CommentSection.module.css'

/** 400·401 은 고정 문구, 403·404 는 서버 문구, 500 은 기본 문구 */
const toCommentError = (error, fallback) => {
  if (COMMENT_ERROR_MESSAGES[error?.status]) return COMMENT_ERROR_MESSAGES[error.status]
  if (error?.status >= 500) return fallback
  return getErrorMessage(error, null, fallback)
}

/**
 * 모임방 댓글 목록 + 작성 (GET·POST·PATCH·DELETE /api/crews/:crewId/comments)
 * - 로그인해야 볼 수 있어요. 토큰이 만료돼 재발급까지 실패하면 로그아웃되면서 로그인 안내로 바뀌어요
 * - 작성자는 모임별 랜덤 닉네임(authorNickname)으로 보여주고, 내 댓글(서버가 준 mine)에만 "· 나" 표시와 [수정]·[삭제] 버튼이 생겨요
 */
export default function CommentSection({ crewId }) {
  const myId = useAuthStore((state) => state.user?.id ?? null)
  const navigate = useNavigate()

  if (myId === null) {
    return (
      <section>
        <SectionHeader title="댓글" />
        <Card padding="none">
          <div className={styles.guest}>
            <p className={styles.empty}>로그인하면 모임 댓글을 보고 쓸 수 있어요.</p>
            <Button variant="outline" size="sm" onClick={() => navigate(`${PATHS.LOGIN}?tab=login`)}>
              로그인
            </Button>
          </div>
        </Card>
      </section>
    )
  }

  // 모임이나 로그인한 사람이 바뀌면 목록을 처음부터 다시 불러와요
  return <CommentList key={`${crewId}-${myId}`} crewId={crewId} />
}

function CommentList({ crewId }) {
  const [comments, setComments] = useState([])
  const [hasNext, setHasNext] = useState(false)
  const [nextCursor, setNextCursor] = useState(null)
  const [status, setStatus] = useState('loading') // loading | idle | error | loadingMore | moreError | refreshing
  const [loadError, setLoadError] = useState('')
  const [text, setText] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState('')
  const [openCommentIds, setOpenCommentIds] = useState(() => new Set()) // 수정·삭제 확인을 열어 둔 댓글

  // 더 불러올 때, 그사이 내가 작성해서 이미 목록에 넣은 댓글은 빼요
  const applyPage = (page, { append }) => {
    setComments((prev) => {
      if (!append) return page.comments
      const loadedIds = new Set(prev.map((comment) => comment.commentId))
      return [...prev, ...page.comments.filter((comment) => !loadedIds.has(comment.commentId))]
    })
    setHasNext(page.hasNext)
    setNextCursor(page.nextCursor)
    setStatus('idle')
  }

  const failLoading = (error, nextStatus) => {
    setLoadError(toCommentError(error, '댓글을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'))
    setStatus(nextStatus)
  }

  // 첫 페이지 (StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요)
  useEffect(() => {
    let ignore = false
    getCrewComments({ crewId })
      .then((page) => !ignore && applyPage(page, { append: false }))
      .catch((error) => !ignore && failLoading(error, 'error'))
    return () => {
      ignore = true
    }
  }, [crewId])

  const retryFirstPage = () => {
    setStatus('loading')
    getCrewComments({ crewId })
      .then((page) => applyPage(page, { append: false }))
      .catch((error) => failLoading(error, 'error'))
  }

  // [↻] 처음 페이지부터 다시 불러와요 (커서·더보기로 늘어난 목록도 처음 상태로). 불러오는 동안 지금 목록은 그대로 보여줘요
  // 버튼이 비활성으로 다시 그려지기 전에 연달아 눌려도 요청은 한 번만 보내요
  const refreshingRef = useRef(false)
  const refresh = () => {
    if (refreshingRef.current) return
    refreshingRef.current = true
    setStatus('refreshing')
    getCrewComments({ crewId })
      .then((page) => applyPage(page, { append: false }))
      .catch((error) => failLoading(error, 'error'))
      .finally(() => {
        refreshingRef.current = false
      })
  }

  const loadMore = () => {
    setStatus('loadingMore')
    getCrewComments({ crewId, cursor: nextCursor })
      .then((page) => applyPage(page, { append: true }))
      .catch((error) => failLoading(error, 'moreError'))
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    const content = text.trim()
    if (!content || submitting) return
    setSubmitting(true)
    setFormError('')
    try {
      const created = await createCrewComment(crewId, content)
      setComments((prev) => [...prev, created])
      setText('')
    } catch (error) {
      setFormError(toCommentError(error, '댓글을 등록하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    } finally {
      setSubmitting(false)
    }
  }

  const replaceComment = (updated) =>
    setComments((prev) => prev.map((comment) => (comment.commentId === updated.commentId ? updated : comment)))
  const removeComment = (commentId) => {
    setComments((prev) => prev.filter((comment) => comment.commentId !== commentId))
    changeOpen(commentId, false)
  }
  const changeOpen = (commentId, open) =>
    setOpenCommentIds((prev) => {
      if (prev.has(commentId) === open) return prev
      const next = new Set(prev)
      if (open) next.add(commentId)
      else next.delete(commentId)
      return next
    })

  // 수정 중인 글이 날아가지 않게, 수정·삭제 확인을 열어 둔 동안에는 새로고침을 막아요
  const editing = openCommentIds.size > 0
  const busy = status === 'loading' || status === 'loadingMore' || status === 'refreshing' || submitting

  // TODO: 서버가 "이 모임에서 내 닉네임"을 따로 주지 않아서, 불러온 댓글 중 내 댓글의 닉네임을 써요 (없으면 "나")
  const myNickname = comments.find((comment) => comment.mine)?.authorNickname

  // 다 불러오지 않았으면 개수 뒤에 + 를 붙여요
  const title = status === 'loading' || status === 'error' ? '댓글' : `댓글 ${comments.length}${hasNext ? '+' : ''}`

  return (
    <section aria-busy={status === 'refreshing'}>
      <div className={styles.titleRow}>
        <SectionHeader title={title} />
        <Button
          variant="ghost"
          className={`${styles.refresh} ${status === 'refreshing' ? styles.spinning : ''}`}
          aria-label="댓글 새로고침"
          title={editing ? '수정 중인 댓글을 저장하거나 취소하면 새로고침할 수 있어요' : undefined}
          disabled={busy || editing}
          onClick={refresh}
        >
          <RefreshIcon />
        </Button>
      </div>
      <Card padding="none">
        {status === 'loading' && <p className={styles.empty}>댓글을 불러오는 중이에요…</p>}

        {status === 'error' && (
          <div className={styles.guest}>
            <p className={styles.empty} role="alert">
              {loadError}
            </p>
            <Button variant="outline" size="sm" onClick={retryFirstPage}>
              다시 시도
            </Button>
          </div>
        )}

        {status !== 'loading' && status !== 'error' && comments.length === 0 && (
          <p className={styles.empty}>첫 댓글을 남겨보세요.</p>
        )}

        {/* 불러오기 실패(새로고침 실패 포함)·다시 시도 중에는 처음 실패 화면처럼 오류 문구만 보여줘요 */}
        {status !== 'loading' && status !== 'error' && comments.length > 0 && (
          <ul>
            {comments.map((comment) => (
              <CommentItem
                key={comment.commentId}
                crewId={crewId}
                comment={comment}
                onUpdated={replaceComment}
                onDeleted={removeComment}
                onOpenChange={changeOpen}
              />
            ))}
          </ul>
        )}

        {hasNext && status === 'idle' && (
          <Button variant="ghost" fullWidth onClick={loadMore}>
            댓글 더보기
          </Button>
        )}
        {status === 'loadingMore' && <p className={styles.empty}>더 불러오는 중이에요…</p>}
        {status === 'moreError' && (
          <Button variant="ghost" fullWidth onClick={loadMore}>
            {loadError} 다시 시도
          </Button>
        )}

        {status !== 'loading' && status !== 'error' && (
          <form className={styles.form} onSubmit={handleSubmit}>
            <div className={styles.formRow}>
              <Avatar name={myNickname ? getAvatarInitial(myNickname) : '나'} size="sm" />
              <div className={styles.input}>
                <Input
                  placeholder="댓글을 입력하세요"
                  aria-label="댓글 입력"
                  maxLength={COMMENT_MAX_LENGTH}
                  value={text}
                  onChange={(e) => setText(e.target.value)}
                  disabled={submitting}
                  className={styles.roundInput}
                />
              </div>
              {/* 새로고침 응답이 방금 쓴 댓글을 덮어쓰지 않게, 새로고침 중에는 게시를 잠시 막아요 */}
              <Button type="submit" size="sm" disabled={!text.trim() || submitting || status === 'refreshing'}>
                게시
              </Button>
            </div>
            <span className={styles.count}>
              {text.length}/{COMMENT_MAX_LENGTH}
            </span>
          </form>
        )}
        {formError && (
          <p className={`${styles.error} ${styles.formError}`} role="alert">
            {formError}
          </p>
        )}
      </Card>
    </section>
  )
}

/** 댓글 한 개. 내 댓글이면 [수정]·[삭제] 버튼. 수정은 그 자리에서, 삭제는 한 번 더 물어봐요 */
function CommentItem({ crewId, comment, onUpdated, onDeleted, onOpenChange }) {
  const [mode, setMode] = useState('view') // view | edit | confirmDelete
  const [editText, setEditText] = useState(comment.content)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const { mine } = comment
  const authorName = comment.authorNickname || UNKNOWN_AUTHOR_NAME
  const time = formatCommentTime(comment.createdAt)

  // 목록에도 알려서, 수정·삭제 확인이 열려 있는 동안 새로고침을 막게 해요
  const switchMode = (nextMode) => {
    setMode(nextMode)
    onOpenChange(comment.commentId, nextMode !== 'view')
  }

  const changeMode = (nextMode) => {
    switchMode(nextMode)
    setEditText(comment.content)
    setError('')
  }

  const handleSave = async () => {
    const content = editText.trim()
    if (!content) return
    if (content === comment.content) {
      changeMode('view') // 바뀐 게 없으면 요청하지 않아요
      return
    }
    setBusy(true)
    setError('')
    try {
      onUpdated(await updateCrewComment(crewId, comment.commentId, content))
      switchMode('view')
    } catch (err) {
      setError(toCommentError(err, '댓글을 수정하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    } finally {
      setBusy(false)
    }
  }

  // 서버는 204(본문 없음)로 응답해요. 성공하면 목록에서 빼기만 해요
  const handleDelete = async () => {
    setBusy(true)
    setError('')
    try {
      await deleteCrewComment(crewId, comment.commentId)
      onDeleted(comment.commentId)
    } catch (err) {
      setError(toCommentError(err, '댓글을 삭제하지 못했어요. 잠시 후 다시 시도해 주세요.'))
      setBusy(false)
    }
  }

  return (
    <li className={styles.comment}>
      <Avatar name={getAvatarInitial(authorName)} size="sm" />
      <div className={styles.body}>
        <p className={styles.meta}>
          <strong className={styles.author}>{authorName}</strong>
          {mine && <span className={styles.me}>· 나</span>}
          {time && <time dateTime={comment.createdAt}>{time}</time>}
        </p>

        {mode === 'edit' ? (
          <div className={styles.edit}>
            <Input
              aria-label="댓글 수정"
              maxLength={COMMENT_MAX_LENGTH}
              value={editText}
              onChange={(e) => setEditText(e.target.value)}
              disabled={busy}
            />
            <div className={styles.actions}>
              <span className={styles.count}>
                {editText.length}/{COMMENT_MAX_LENGTH}
              </span>
              <Button variant="outline" size="sm" onClick={() => changeMode('view')} disabled={busy}>
                취소
              </Button>
              <Button size="sm" onClick={handleSave} disabled={busy || !editText.trim()}>
                {busy ? '저장 중…' : '저장'}
              </Button>
            </div>
          </div>
        ) : (
          <p className={styles.content}>{comment.content}</p>
        )}

        {mine && mode === 'view' && (
          <div className={styles.textActions}>
            <Button variant="ghost" size="sm" className={styles.textButton} onClick={() => changeMode('edit')}>
              수정
            </Button>
            <Button variant="ghost" size="sm" className={styles.textButton} onClick={() => changeMode('confirmDelete')}>
              삭제
            </Button>
          </div>
        )}

        {mode === 'confirmDelete' && (
          <div className={styles.confirm}>
            <span>이 댓글을 삭제할까요?</span>
            <div className={styles.actions}>
              <Button variant="outline" size="sm" onClick={() => changeMode('view')} disabled={busy}>
                취소
              </Button>
              <Button variant="danger" size="sm" onClick={handleDelete} disabled={busy}>
                {busy ? '삭제 중…' : '삭제'}
              </Button>
            </div>
          </div>
        )}

        {error && (
          <p className={styles.error} role="alert">
            {error}
          </p>
        )}
      </div>
    </li>
  )
}

/** 새로고침 아이콘 (공통 Icon 에 없어서 여기에 둬요). 색은 버튼 글자색(currentColor)을 따라가요 */
function RefreshIcon() {
  return (
    <svg
      width="20"
      height="20"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d="M20 12a8 8 0 1 1-2.34-5.66" />
      <path d="M20 4v5h-5" />
    </svg>
  )
}
