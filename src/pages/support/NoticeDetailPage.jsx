import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getNotice } from '@/api/notices'
import { Button, Card, EmptyState } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { PATHS } from '@/constants/navigation'
import { formatDotDate } from '@/utils/format'
import styles from './NoticeDetailPage.module.css'

/** 공지사항 상세 (로그인 없이 볼 수 있어요) — GET /api/notices/{noticeId} */
export default function NoticeDetailPage() {
  const { id } = useParams()
  const [notice, setNotice] = useState(null)
  const [status, setStatus] = useState('loading') // loading | idle | notFound | error

  const applyError = (error) => setStatus(error.status === 404 ? 'notFound' : 'error')

  // StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요
  useEffect(() => {
    let ignore = false
    getNotice(id)
      .then((data) => {
        if (ignore) return
        setNotice(data)
        setStatus('idle')
      })
      .catch((error) => !ignore && applyError(error))
    return () => {
      ignore = true
    }
  }, [id])

  const retry = () => {
    setStatus('loading')
    getNotice(id)
      .then((data) => {
        setNotice(data)
        setStatus('idle')
      })
      .catch(applyError)
  }

  return (
    <>
      <SubHeader title="공지사항" />
      {status === 'loading' && <p className={styles.status}>공지사항을 불러오는 중이에요…</p>}
      {status === 'notFound' && (
        <EmptyState
          icon="bell"
          title="존재하지 않는 공지사항이에요"
          action={
            <Button to={PATHS.NOTICES} variant="outline" size="sm">
              공지사항 목록
            </Button>
          }
        />
      )}
      {status === 'error' && (
        <EmptyState
          icon="bell"
          title="공지사항을 불러오지 못했어요"
          action={
            <Button variant="outline" size="sm" onClick={retry}>
              다시 시도
            </Button>
          }
        />
      )}
      {status === 'idle' && (
        <Card className={styles.document}>
          <div className={styles.head}>
            <h1 className={styles.title}>{notice.title}</h1>
            <p className={styles.date}>{formatDotDate(notice.createdAt)}</p>
          </div>
          <p className={styles.body}>{notice.content}</p>
        </Card>
      )}
    </>
  )
}
