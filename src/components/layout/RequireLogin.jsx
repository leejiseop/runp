import { Outlet } from 'react-router-dom'
import { Button, EmptyState } from '@/components/common'
import { PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import styles from './RequireLogin.module.css'

/**
 * 로그인해야 들어갈 수 있는 화면을 감싸요 (App.jsx에서 Route로 감싸서 사용)
 * 로그인 전이면 안내 + [로그인하러 가기], 로그인했으면 원래 화면을 그대로 보여줘요.
 */
export default function RequireLogin() {
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  if (isLoggedIn) return <Outlet />

  return (
    <div className={styles.wrap}>
      <EmptyState
        icon="user"
        title="로그인이 필요해요"
        description="코스를 만들려면 먼저 로그인해 주세요."
        action={
          <Button to={PATHS.LOGIN} size="lg">
            로그인하러 가기
          </Button>
        }
      />
    </div>
  )
}
