import { Badge, Card, ListItem } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { NOTICES } from '@/mocks/support'

export default function NoticeListPage() {
  return (
    <>
      <SubHeader title="공지사항" />
      <Card padding="none">
        {NOTICES.map((notice) => (
          <ListItem
            key={notice.id}
            title={notice.title}
            description={notice.createdAt}
            right={notice.pinned && <Badge variant="soft">공지</Badge>}
            onClick={() => {}} // TODO: 공지 상세
          />
        ))}
      </Card>
    </>
  )
}
