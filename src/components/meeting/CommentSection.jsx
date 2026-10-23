import { useState } from 'react'
import { Avatar, Card, IconButton, Input, SectionHeader } from '@/components/common'
import useMeetingStore from '@/stores/useMeetingStore'
import styles from './CommentSection.module.css'

/** 모임방 댓글 목록 + 작성 */
export default function CommentSection({ meetingId, comments }) {
  const addComment = useMeetingStore((state) => state.addComment)
  const [text, setText] = useState('')

  const handleSubmit = (e) => {
    e.preventDefault()
    if (!text.trim()) return
    addComment(meetingId, text.trim())
    setText('')
  }

  return (
    <section>
      <SectionHeader title={`댓글 ${comments.length}`} />
      <Card padding="none">
        {comments.length === 0 ? (
          <p className={styles.empty}>첫 댓글을 남겨보세요.</p>
        ) : (
          <ul>
            {comments.map((comment) => (
              <li key={comment.id} className={styles.comment}>
                <Avatar name={comment.author} size="sm" />
                <div>
                  <p className={styles.meta}>
                    <strong>{comment.author}</strong>
                    <span>{comment.createdAt}</span>
                  </p>
                  <p className={styles.content}>{comment.content}</p>
                </div>
              </li>
            ))}
          </ul>
        )}
        <form className={styles.form} onSubmit={handleSubmit}>
          <div className={styles.input}>
            <Input placeholder="댓글을 입력하세요" aria-label="댓글 입력" maxLength={200} value={text} onChange={(e) => setText(e.target.value)} />
          </div>
          <IconButton type="submit" icon="send" label="댓글 등록" disabled={!text.trim()} className={styles.send} />
        </form>
      </Card>
    </section>
  )
}
