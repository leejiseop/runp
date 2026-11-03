import { useEffect, useState } from 'react'
import { Navigate, useParams } from 'react-router-dom'
import { getMyInquiry } from '@/api/inquiries'
import { Badge, Button, Card, EmptyState } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { INQUIRY_STATUS } from '@/constants/inquiry'
import { PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import { formatDotDate } from '@/utils/format'
import styles from './InquiryDetailPage.module.css'

/** 나의 문의 상세: 내가 쓴 내용 + 운영진 답변 (로그인 필요) */
export default function InquiryDetailPage() {
  const isLoggedIn = useAuthStore((state) => state.user !== null)

  // 로그인 전에 주소로 바로 들어온 경우
  if (!isLoggedIn) return <Navigate to={PATHS.LOGIN} replace />

  return (
    <>
      <SubHeader title="나의 문의" />
      <InquiryDetail />
    </>
  )
}

/** GET /api/members/me/inquiries/{inquiryId} — 남의 문의(403)·없는 문의(404)는 같은 안내를 보여줘요 */
function InquiryDetail() {
  const { id } = useParams()
  const [inquiry, setInquiry] = useState(null)
  const [status, setStatus] = useState('loading') // loading | idle | notFound | error

  const applyError = (error) => setStatus(error.status === 403 || error.status === 404 ? 'notFound' : 'error')

  // StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요
  useEffect(() => {
    let ignore = false
    getMyInquiry(id)
      .then((data) => {
        if (ignore) return
        setInquiry(data)
        setStatus('idle')
      })
      .catch((error) => !ignore && applyError(error))
    return () => {
      ignore = true
    }
  }, [id])

  const retry = () => {
    setStatus('loading')
    getMyInquiry(id)
      .then((data) => {
        setInquiry(data)
        setStatus('idle')
      })
      .catch(applyError)
  }

  if (status === 'loading') return <p className={styles.status}>문의를 불러오는 중이에요…</p>

  if (status === 'notFound') {
    return (
      <EmptyState
        icon="headset"
        title="문의를 찾을 수 없어요"
        action={
          <Button to={PATHS.INQUIRIES} variant="outline" size="sm">
            나의 문의 목록
          </Button>
        }
      />
    )
  }

  if (status === 'error') {
    return (
      <EmptyState
        icon="headset"
        title="문의를 불러오지 못했어요"
        action={
          <Button variant="outline" size="sm" onClick={retry}>
            다시 시도
          </Button>
        }
      />
    )
  }

  const inquiryStatus = INQUIRY_STATUS[inquiry.status]

  return (
    <div className={styles.page}>
      <Card className={styles.document}>
        <div className={styles.head}>
          {inquiryStatus && (
            <Badge tone={inquiryStatus.tone} variant={inquiryStatus.variant}>
              {inquiryStatus.label}
            </Badge>
          )}
          <h1 className={styles.title}>{inquiry.title}</h1>
          <p className={styles.date}>{formatDotDate(inquiry.createdAt)}</p>
        </div>
        <p className={styles.body}>{inquiry.content}</p>
      </Card>

      <section>
        <h2 className={styles.answerTitle}>운영진 답변</h2>
        {inquiry.answer ? (
          <Card className={styles.document}>
            <p className={styles.body}>{inquiry.answer}</p>
            {inquiry.answeredAt && <p className={styles.date}>{formatDotDate(inquiry.answeredAt)} 답변</p>}
          </Card>
        ) : (
          <Card>
            <p className={styles.waiting}>답변을 준비하고 있어요. 답변이 등록되면 여기에서 확인할 수 있어요.</p>
          </Card>
        )}
      </section>
    </div>
  )
}
