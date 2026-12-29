import { getNotices } from '@/api/notices'
import { Button, Card, EmptyState, ListItem } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { noticeDetailPath } from '@/constants/navigation'
import usePagedList from '@/hooks/usePagedList'
import { formatDotDate } from '@/utils/format'
import styles from './NoticeListPage.module.css'

/** 공지사항 목록 (최신순 무한 스크롤, 로그인 없이 볼 수 있어요) — GET /api/notices */
export default function NoticeListPage() {
  const { items, hasNext, status, retry, loadMore, sentinelRef } = usePagedList(getNotices, {
    listKey: 'notices',
    idKey: 'noticeId',
  })

  return (
    <>
      <SubHeader title="공지사항" />
      {status === 'loading' && <p className={styles.status}>공지사항을 불러오는 중이에요…</p>}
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
      {status !== 'loading' && status !== 'error' && items.length === 0 && <EmptyState icon="bell" title="등록된 공지사항이 없어요" />}
      {items.length > 0 && (
        <Card padding="none">
          {items.map((notice) => (
            <ListItem
              key={notice.noticeId}
              title={notice.title}
              description={formatDotDate(notice.createdAt)}
              to={noticeDetailPath(notice.noticeId)}
            />
          ))}
        </Card>
      )}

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
