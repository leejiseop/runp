import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Avatar, Button, Card, IconButton, Input, SectionHeader } from '@/components/common'
import { getErrorMessage } from '@/api/client'
import { createCrewComment, deleteCrewComment, getCrewComments, updateCrewComment } from '@/api/crewComments'
import { COMMENT_ERROR_MESSAGES, COMMENT_MAX_LENGTH, getCommentAuthorName } from '@/constants/comment'
import { PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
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
 * - 내가 쓴 댓글(응답 memberId = 로그인한 내 id)에만 [수정]·[삭제] 버튼이 생겨요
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
  return <CommentList key={`${crewId}-${myId}`} crewId={crewId} myId={myId} />
}

function CommentList({ crewId, myId }) {
  const [comments, setComments] = useState([])
  const [hasNext, setHasNext] = useState(false)
  const [nextCursor, setNextCursor] = useState(null)
  const [status, setStatus] = useState('loading') // loading | idle | error | loadingMore | moreError
  const [loadError, setLoadError] = useState('')
  const [text, setText] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState('')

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
  const removeComment = (commentId) => setComments((prev) => prev.filter((comment) => comment.commentId !== commentId))

  // 다 불러오지 않았으면 개수 뒤에 + 를 붙여요
  const title = status === 'loading' || status === 'error' ? '댓글' : `댓글 ${comments.length}${hasNext ? '+' : ''}`

  return (
    <section>
      <SectionHeader title={title} />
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

        {comments.length > 0 && (
          <ul>
            {comments.map((comment) => (
              <CommentItem
                key={comment.commentId}
                crewId={crewId}
                comment={comment}
                mine={comment.memberId === myId}
                onUpdated={replaceComment}
                onDeleted={removeComment}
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
            <div className={styles.input}>
              <Input
                placeholder="댓글을 입력하세요"
                aria-label="댓글 입력"
                maxLength={COMMENT_MAX_LENGTH}
                value={text}
                onChange={(e) => setText(e.target.value)}
                disabled={submitting}
              />
            </div>
            <span className={styles.count}>
              {text.length}/{COMMENT_MAX_LENGTH}
            </span>
            <IconButton
              type="submit"
              icon="send"
              label="댓글 등록"
              disabled={!text.trim() || submitting}
              className={styles.send}
            />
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
function CommentItem({ crewId, comment, mine, onUpdated, onDeleted }) {
  const [mode, setMode] = useState('view') // view | edit | confirmDelete
  const [editText, setEditText] = useState(comment.content)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const authorName = getCommentAuthorName(comment.memberId, mine)

  const changeMode = (nextMode) => {
    setMode(nextMode)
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
      setMode('view')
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
      <Avatar name={authorName} size="sm" />
      <div className={styles.body}>
        <div className={styles.head}>
          <strong className={styles.meta}>{authorName}</strong>
          {mine && mode === 'view' && (
            <div className={styles.actions}>
              <Button variant="outline" size="sm" onClick={() => changeMode('edit')}>
                수정
              </Button>
              <Button variant="ghost" size="sm" onClick={() => changeMode('confirmDelete')}>
                삭제
              </Button>
            </div>
          )}
        </div>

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
