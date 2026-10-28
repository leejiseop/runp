import { Link, Navigate } from 'react-router-dom'
import { Avatar, Card, ListItem, SectionHeader } from '@/components/common'
import Icon from '@/components/icons/Icon'
import MannerGauge from '@/components/mypage/MannerGauge'
import { guidePath, myRecordsPath, PATHS } from '@/constants/navigation'
import { INITIAL_MANNER_SCORE } from '@/constants/user'
import useMyRecords from '@/hooks/useMyRecords'
import useAuthStore from '@/stores/useAuthStore'
import styles from './MyPage.module.css'

/** 마이페이지: 계정정보 → 매너점수 → 러닝 기록 → 계정 관리 */
export default function MyPage() {
  const user = useAuthStore((state) => state.user)
  const logout = useAuthStore((state) => state.logout)
  const { runs, courses, reviews } = useMyRecords()

  // 로그인 전에 주소(/mypage)로 바로 들어온 경우, 그리고 로그아웃한 직후 → 로그인 화면으로
  if (!user) return <Navigate to={PATHS.LOGIN} replace />

  // 로그인 응답(user)에는 id·loginId·email만 있어요. 닉네임·지역은 없고, 매너점수는 아직 API가 없어요.
  // TODO: 매너점수 API(GET) 연동 후 user.mannerScore 대신 그 값을 사용
  const mannerScore = user.mannerScore ?? INITIAL_MANNER_SCORE

  return (
    <div className={styles.page}>
      {/* 계정정보 */}
      <Card className={styles.account}>
        <Avatar name={user.loginId} size="lg" />
        <div>
          <p className={styles.name}>{user.loginId}</p>
          <p className={styles.sub}>{user.email}</p>
          {user.region && <p className={styles.sub}>{user.region}</p>}
        </div>
      </Card>

      {/* 매너점수 */}
      <section>
        <SectionHeader title="매너점수" />
        <Card className={styles.manner}>
          <MannerGauge score={mannerScore} />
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

      {/* 계정 관리 */}
      <section>
        <SectionHeader title="계정 관리" />
        <Card padding="none">
          <ListItem icon="close" title="차단 목록 관리" to={PATHS.BLOCK_LIST} />
          <ListItem icon="edit" title="사용자 정보 수정" description="비밀번호 변경" to={PATHS.PASSWORD_CHANGE} />
          <ListItem icon="logout" title="로그아웃" onClick={logout} />
          <ListItem icon="user" title="회원 탈퇴" to={PATHS.WITHDRAW} />
        </Card>
      </section>
    </div>
  )
}
