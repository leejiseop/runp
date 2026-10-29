import { Navigate } from 'react-router-dom'
import { getMyInquiries } from '@/api/inquiries'
import { Badge, Button, Card, EmptyState, ListItem } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { INQUIRY_STATUS } from '@/constants/inquiry'
import { inquiryDetailPath, PATHS } from '@/constants/navigation'
import usePagedList from '@/hooks/usePagedList'
import useAuthStore from '@/stores/useAuthStore'
import { formatDotDate } from '@/utils/format'
import styles from './InquiryListPage.module.css'

/** 나의 민원: 더보기 메뉴 [고객센터 > 나의 민원]에서 들어와요 (로그인 필요) */
export default function InquiryListPage() {
  const isLoggedIn = useAuthStore((state) => state.user !== null)

  // 로그인 전에 주소로 바로 들어온 경우
  if (!isLoggedIn) return <Navigate to={PATHS.LOGIN} replace />

  return (
    <>
      <SubHeader title="나의 민원" />
      <InquiryList />
      <div className={styles.bottomAction}>
        <Button to={PATHS.INQUIRY_CREATE} variant="secondary" fullWidth leftIcon="edit">
          민원 작성하기
        </Button>
      </div>
    </>
  )
}

/** 내가 쓴 민원 (최신순 무한 스크롤) — GET /api/members/me/inquiries */
function InquiryList() {
  const { items, hasNext, status, retry, loadMore, sentinelRef } = usePagedList(getMyInquiries, {
    listKey: 'inquiries',
    idKey: 'inquiryId',
  })

  if (status === 'loading') return <p className={styles.status}>민원을 불러오는 중이에요…</p>

  if (status === 'error') {
    return (
      <EmptyState
        icon="headset"
        title="민원을 불러오지 못했어요"
        action={
          <Button variant="outline" size="sm" onClick={retry}>
            다시 시도
          </Button>
        }
      />
    )
  }

  if (items.length === 0) return <EmptyState icon="headset" title="작성한 민원이 없어요" />

  return (
    <>
      <Card padding="none">
        {items.map((inquiry) => {
          const inquiryStatus = INQUIRY_STATUS[inquiry.status]
          return (
            <ListItem
              key={inquiry.inquiryId}
              title={inquiry.title}
              description={formatDotDate(inquiry.createdAt)}
              right={
                inquiryStatus && (
                  <Badge tone={inquiryStatus.tone} variant={inquiryStatus.variant}>
                    {inquiryStatus.label}
                  </Badge>
                )
              }
              to={inquiryDetailPath(inquiry.inquiryId)}
            />
          )
        })}
      </Card>

      {hasNext && <div ref={sentinelRef} className={styles.sentinel} />}
      {status === 'loadingMore' && <p className={styles.status}>더 불러오는 중이에요…</p>}
      {status === 'moreError' && (
        <div className={styles.status}>
          <Button variant="outline" size="sm" onClick={loadMore}>
            다시 불러오기
          </Button>
        </div>
      )}
    </>
  )
}
