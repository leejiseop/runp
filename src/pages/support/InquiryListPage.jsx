import { Badge, Button, Card, EmptyState, ListItem } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { PATHS } from '@/constants/navigation'
import { INQUIRIES } from '@/mocks/support'
import styles from './InquiryListPage.module.css'

const STATUS = {
  WAITING: { label: '답변대기', tone: 'gray', variant: 'soft' },
  ANSWERED: { label: '답변완료', tone: 'primary', variant: 'solid' },
}

export default function InquiryListPage() {
  return (
    <>
      <SubHeader title="나의 민원" />
      {INQUIRIES.length === 0 ? (
        <EmptyState icon="headset" title="작성한 민원이 없어요" />
      ) : (
        <Card padding="none">
          {INQUIRIES.map((inquiry) => {
            const status = STATUS[inquiry.status]
            return (
              <ListItem
                key={inquiry.id}
                title={inquiry.title}
                description={inquiry.createdAt}
                right={
                  <Badge tone={status.tone} variant={status.variant}>
                    {status.label}
                  </Badge>
                }
                onClick={() => {}} // TODO: 민원 상세
              />
            )
          })}
        </Card>
      )}
      <div className={styles.bottomAction}>
        <Button to={PATHS.INQUIRY_CREATE} variant="secondary" fullWidth leftIcon="edit">
          민원 작성하기
        </Button>
      </div>
    </>
  )
}
