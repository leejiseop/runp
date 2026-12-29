import styles from './GuestLoginButton.module.css'

/**
 * 게스트로 로그인 버튼 (시연용) — 회원가입 없이 둘러볼 수 있게, 누르면 서버가 임의의 계정을 만들고 로그인시켜요.
 * @param onClick  () => void
 * @param disabled 요청 중에는 눌리지 않게 막아요
 */
export default function GuestLoginButton({ onClick, disabled = false }) {
  return (
    <button type="button" className={styles.button} onClick={onClick} disabled={disabled}>
      게스트로 로그인
    </button>
  )
}
