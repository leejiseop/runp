import { KAKAO_REST_API_KEY, startKakaoLogin } from '@/utils/kakaoLogin'
import styles from './KakaoLoginButton.module.css'

/**
 * 카카오 로그인 버튼 — 누르면 카카오 로그인 화면으로 이동해요.
 * VITE_KAKAO_REST_API_KEY 가 없으면 아무것도 그리지 않아요.
 * 색·모양은 카카오 디자인 가이드를 따라요 (노란 배경 + 말풍선 심볼).
 */
export default function KakaoLoginButton({ disabled = false }) {
  if (!KAKAO_REST_API_KEY) return null

  return (
    <button type="button" className={styles.button} onClick={startKakaoLogin} disabled={disabled}>
      <svg className={styles.symbol} viewBox="0 0 24 24" aria-hidden="true">
        <path d="M12 3C6.48 3 2 6.58 2 11c0 2.85 1.87 5.35 4.68 6.77-.15.53-.96 3.4-.99 3.63 0 0-.02.17.09.24.11.06.24.01.24.01.31-.04 3.62-2.37 4.19-2.77.58.08 1.17.12 1.79.12 5.52 0 10-3.58 10-8S17.52 3 12 3z" />
      </svg>
      카카오로 계속하기
    </button>
  )
}
