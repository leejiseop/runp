import { Link } from 'react-router-dom'
import { Avatar, Card, ListItem, SectionHeader } from '@/components/common'
import Icon from '@/components/icons/Icon'
import MannerGauge from '@/components/mypage/MannerGauge'
import { guidePath, myRecordsPath } from '@/constants/navigation'
import { CURRENT_USER } from '@/constants/user'
import useMyRecords from '@/hooks/useMyRecords'
import styles from './MyPage.module.css'

/** 마이페이지: 계정정보 → 매너점수 → 러닝 기록 → 계정 관리 */
export default function MyPage() {
  const { runs, courses, reviews } = useMyRecords()

  return (
    <div className={styles.page}>
      {/* 계정정보 */}
      <Card className={styles.account}>
        <Avatar name={CURRENT_USER.name} size="lg" />
        <div>
          <p className={styles.name}>{CURRENT_USER.name}</p>
          <p className={styles.sub}>{CURRENT_USER.email}</p>
          <p className={styles.sub}>{CURRENT_USER.region}</p>
        </div>
      </Card>

      {/* 매너점수 */}
      <section>
        <SectionHeader title="매너점수" />
        <Card className={styles.manner}>
          <MannerGauge score={CURRENT_USER.mannerScore} />
          <p className={styles.mannerCaption}>함께 뛴 러너들의 평가로 만들어져요</p>
          <Link to={guidePath('manner')} className={styles.mannerLink}>
            매너점수 평가 방식 보기
            <Icon name="chevronRight" size={14} />
          </Link>
        </Card>
      </section>

      {/* 러닝 기록 */}
      <section>
        <SectionHeader title="러닝 기록" />
        <Card padding="none">
          <ListItem icon="route" title="내가 달린 코스" description={`${runs.length}개`} to={myRecordsPath('runs')} />
          <ListItem icon="mapPin" title="내가 만든 코스" description={`${courses.length}개`} to={myRecordsPath('courses')} />
          <ListItem icon="message" title="내가 쓴 후기" description={`${reviews.length}개`} to={myRecordsPath('reviews')} />
        </Card>
      </section>

      {/* 계정 관리 — TODO: 각 화면은 로그인 기능과 함께 구현 */}
      <section>
        <SectionHeader title="계정 관리" />
        <Card padding="none">
          <ListItem icon="close" title="차단 목록 관리" onClick={() => {}} />
          <ListItem icon="edit" title="사용자 정보 수정" description="닉네임, 비밀번호 등" onClick={() => {}} />
          <ListItem icon="logout" title="로그아웃" onClick={() => {}} />
        </Card>
      </section>
    </div>
  )
}
