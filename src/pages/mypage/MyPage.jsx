import { Avatar, Card, ListItem, StatGrid } from '@/components/common'
import { CURRENT_USER } from '@/constants/user'
import styles from './MyPage.module.css'

const STATS = [
  { label: '총 거리', value: '128.4km', tone: 'primary' },
  { label: '러닝 횟수', value: '32회', tone: 'primary' },
  { label: '평균 페이스', value: `6'12"`, tone: 'primary' },
]

export default function MyPage() {
  return (
    <div className={styles.page}>
      <Card className={styles.profile}>
        <Avatar name={CURRENT_USER.name} size="lg" />
        <div>
          <p className={styles.name}>{CURRENT_USER.name}</p>
          <p className={styles.sub}>서울 · 마포구 · 함께한 모임 12회</p>
        </div>
      </Card>

      <StatGrid items={STATS} />

      <Card padding="none">
        <ListItem icon="mapPin" title="내가 만든 코스" onClick={() => {}} />
        <ListItem icon="users" title="참여한 모임" onClick={() => {}} />
        <ListItem icon="heart" title="찜한 코스" onClick={() => {}} />
        <ListItem icon="bell" title="알림 설정" onClick={() => {}} />
      </Card>

      <Card padding="none">
        <ListItem icon="logout" title="로그아웃" onClick={() => {}} />
      </Card>
    </div>
  )
}
