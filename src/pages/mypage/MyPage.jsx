import { useEffect, useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { getMyCourses } from '@/api/courses'
import { getMyMannerscore } from '@/api/mannerscores'
import { getMyReviews } from '@/api/reviews'
import { getMyRunningRecords } from '@/api/runningRecords'
import { Avatar, Button, Card, ListItem, Modal, SectionHeader } from '@/components/common'
import Icon from '@/components/icons/Icon'
import MannerGauge from '@/components/mypage/MannerGauge'
import { guidePath, myRecordsPath, PATHS } from '@/constants/navigation'
import { GENERATED_LOGIN_ID_RULE } from '@/constants/user'
import useAuthStore from '@/stores/useAuthStore'
import styles from './MyPage.module.css'

/** 마이페이지: 계정정보 → 매너점수 → 러닝 기록 → 계정 관리 */
export default function MyPage() {
  const user = useAuthStore((state) => state.user)

  // 로그인 전에 주소(/mypage)로 바로 들어온 경우, 그리고 로그아웃한 직후 → 로그인 화면으로
  if (!user) return <Navigate to={PATHS.LOGIN} replace />

  // 하단 탭 화면은 <Activity>로 숨겨 둘 뿐 사라지지 않아요(TabPanels). 화면 상태를 여기(MyPage)에 두면
  // 로그아웃해도 남아 있다가 다시 로그인했을 때 그대로 보여요 ("로그아웃 중…" 확인 창 등).
  // 그래서 상태는 로그인한 동안에만 그리는 MyPageContent 에 두고, 회원이 바뀌면 key 로 새로 그려요.
  return <MyPageContent key={user.id} user={user} />
}

function MyPageContent({ user }) {
  const logout = useAuthStore((state) => state.logout)
  const [logoutOpen, setLogoutOpen] = useState(false) // "로그아웃할까요?" 확인 창
  const [loggingOut, setLoggingOut] = useState(false)
  const myRunCount = useMyCount(fetchMyRunCount)
  const myCourseCount = useMyCount(fetchMyCourseCount)
  const myReviewCount = useMyCount(fetchMyReviewCount)

  // logout 은 실패해도 던지지 않고 user 를 지워요 → MyPage 의 Navigate 로 로그인 화면에 가고, 이 화면의 상태는 사라져요
  const confirmLogout = async () => {
    setLoggingOut(true)
    await logout()
  }

  // 소셜 로그인으로 가입해 아이디를 직접 만들지 않은 회원은 자동으로 만든 아이디 대신 이메일만 보여줘요
  const hasOwnLoginId = !GENERATED_LOGIN_ID_RULE.test(user.loginId)
  const displayName = hasOwnLoginId ? user.loginId : user.email

  // 로그인 응답(user)에는 id·loginId·email만 있어요. 닉네임·지역은 없고, 매너점수는 아래 MannerScoreCard 가 따로 불러와요.
  return (
    <div className={styles.page}>
      {/* 계정정보 */}
      <Card className={styles.account}>
        <Avatar name={displayName} size="lg" />
        <div className={styles.accountInfo}>
          <p className={styles.name}>{displayName}</p>
          {hasOwnLoginId && <p className={styles.sub}>{user.email}</p>}
          {user.region && <p className={styles.sub}>{user.region}</p>}
        </div>
      </Card>

      {/* 매너점수 */}
      <section>
        <SectionHeader title="매너점수" />
        <MannerScoreCard />
      </section>

      {/* 러닝 기록 */}
      <section>
        <SectionHeader title="러닝 기록" />
        <Card padding="none">
          <ListItem
            icon="route"
            title="내가 달린 코스"
            description={myRunCount === null ? undefined : `${myRunCount}개`}
            to={myRecordsPath('runs')}
          />
          <ListItem
            icon="mapPin"
            title="내가 만든 코스"
            description={myCourseCount === null ? undefined : `${myCourseCount}개`}
            to={myRecordsPath('courses')}
          />
          <ListItem
            icon="message"
            title="내가 쓴 후기"
            description={myReviewCount === null ? undefined : `${myReviewCount}개`}
            to={myRecordsPath('reviews')}
          />
        </Card>
      </section>

      {/* 계정 관리 */}
      <section>
        <SectionHeader title="계정 관리" />
        <Card padding="none">
          <ListItem icon="close" title="차단 목록 관리" to={PATHS.BLOCK_LIST} />
          <ListItem icon="edit" title="사용자 정보 수정" description="비밀번호 변경" to={PATHS.PASSWORD_CHANGE} />
          <ListItem icon="file" title="약관 동의 관리" to={PATHS.MY_TERMS} />
          <ListItem icon="logout" title="로그아웃" onClick={() => setLogoutOpen(true)} />
          <ListItem icon="user" title="회원 탈퇴" to={PATHS.WITHDRAW} />
        </Card>
      </section>

      <Modal
        open={logoutOpen}
        onClose={() => !loggingOut && setLogoutOpen(false)}
        title="로그아웃할까요?"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={() => setLogoutOpen(false)} disabled={loggingOut}>
              취소
            </Button>
            <Button fullWidth onClick={confirmLogout} disabled={loggingOut}>
              {loggingOut ? '로그아웃 중…' : '로그아웃'}
            </Button>
          </div>
        }
      >
        <p className={styles.modalText}>다시 이용하려면 아이디와 비밀번호로 로그인해야 해요.</p>
      </Modal>
    </div>
  )
}

/** 매너점수 카드: 화면에 생길 때 GET /api/mannerscores/me 로 내 점수를 불러와 게이지로 보여줘요 */
function MannerScoreCard() {
  const [score, setScore] = useState(null)
  const [status, setStatus] = useState('loading') // loading | idle | error

  const applyScore = (data) => {
    setScore(data.score)
    setStatus('idle')
  }

  // StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요
  useEffect(() => {
    let ignore = false
    getMyMannerscore()
      .then((data) => !ignore && applyScore(data))
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [])

  const retry = () => {
    setStatus('loading')
    getMyMannerscore()
      .then(applyScore)
      .catch(() => setStatus('error'))
  }

  return (
    <Card className={styles.manner}>
      {status === 'loading' && <p className={styles.mannerStatus}>매너점수를 불러오는 중이에요…</p>}
      {status === 'error' && (
        <div className={styles.mannerStatus}>
          <p>매너점수를 불러오지 못했어요</p>
          <Button variant="outline" size="sm" onClick={retry}>
            다시 시도
          </Button>
        </div>
      )}
      {status === 'idle' && <MannerGauge score={score} />}
      <p className={styles.mannerCaption}>함께 뛴 러너들의 평가로 만들어져요</p>
      <Link to={guidePath('manner')} className={styles.mannerLink}>
        매너점수 평가 방식 보기
        <Icon name="chevronRight" size={14} />
      </Link>
    </Card>
  )
}

// 개수만 필요해서 1개만 요청하고 전체 개수만 꺼내요
const fetchMyRunCount = () => getMyRunningRecords({ size: 1 }).then((data) => data.totalCount)
const fetchMyCourseCount = () => getMyCourses({ size: 1 }).then((data) => data.totalElements)
const fetchMyReviewCount = () => getMyReviews({ size: 1 }).then((data) => data.totalCount)

/**
 * 마이페이지 "N개" 표시용 개수 (내가 달린 코스 · 내가 만든 코스 · 내가 쓴 후기)
 * 불러오기 전이거나 실패하면 null (개수를 표시하지 않아요)
 * 로그인한 동안에만 그리는 MyPageContent 에서 써서, 로그아웃하면 요청·개수가 같이 사라져요
 * @param fetchCount  개수를 돌려주는 요청 함수 (위의 fetchMyCourseCount 등)
 */
function useMyCount(fetchCount) {
  const [count, setCount] = useState(null)

  useEffect(() => {
    let ignore = false
    fetchCount()
      .then((value) => !ignore && setCount(value))
      .catch(() => {})
    return () => {
      ignore = true
    }
  }, [fetchCount])

  return count
}
