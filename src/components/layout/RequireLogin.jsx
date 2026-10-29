import { Outlet } from 'react-router-dom'
import { Button } from '@/components/common'
import { PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import styles from './RequireLogin.module.css'

/**
 * 로그인해야 들어갈 수 있는 화면을 감싸요 (App.jsx에서 Route로 감싸거나, children으로 화면을 직접 넘겨서 사용)
 * 로그인 전이면 안내 + [로그인하러 가기], 로그인했으면 원래 화면을 그대로 보여줘요.
 * @param description  로그인 전 안내 문구 (화면마다 다르게)
 */
export default function RequireLogin({ children, description = '코스를 만들려면 먼저 로그인해 주세요.' }) {
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  if (isLoggedIn) return children ?? <Outlet />

  return (
    <div className={`${styles.wrap} ${children ? styles.inTab : ''}`}>
      <p className={styles.title}>로그인이 필요해요</p>
      <p className={styles.description}>{description}</p>
      <Button to={PATHS.LOGIN} size="lg" className={styles.button}>
        로그인하러 가기
      </Button>
    </div>
  )
}
