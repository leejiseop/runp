import { useEffect, useRef } from 'react'
import loadGoogleIdentity, { GOOGLE_CLIENT_ID } from '@/utils/loadGoogleIdentity'
import styles from './GoogleLoginButton.module.css'

const MAX_BUTTON_WIDTH = 400 // 구글 버튼이 받는 최대 너비(px)

/**
 * 구글 로그인 버튼 — 구글이 그려 주는 공식 버튼(Google Identity Services)이에요.
 * 누르면 구글 로그인 창이 뜨고, 끝나면 onCredential(구글 ID 토큰)을 불러요. 토큰은 서버가 검증해요 (POST /api/auth/oauth/google).
 * VITE_GOOGLE_CLIENT_ID 가 없으면 아무것도 그리지 않아요.
 * @param onCredential (credential) => void
 * @param onLoadError  스크립트를 불러오지 못했을 때 () => void
 * @param disabled     요청 중에는 눌리지 않게 막아요 (구글 버튼에는 disabled 가 없어서 감싼 div 로 막아요)
 */
export default function GoogleLoginButton({ onCredential, onLoadError, disabled = false }) {
  const containerRef = useRef(null)
  // 버튼은 한 번만 그리고, 콜백은 최신 것을 불러요
  const callbacksRef = useRef({ onCredential, onLoadError })
  useEffect(() => {
    callbacksRef.current = { onCredential, onLoadError }
  })

  useEffect(() => {
    let ignore = false
    loadGoogleIdentity()
      .then((googleId) => {
        const container = containerRef.current
        if (ignore || !container) return
        googleId.initialize({
          client_id: GOOGLE_CLIENT_ID,
          callback: ({ credential }) => callbacksRef.current.onCredential(credential),
        })
        googleId.renderButton(container, {
          type: 'standard',
          theme: 'outline',
          size: 'large',
          text: 'continue_with', // "Google 계정으로 계속하기"
          shape: 'rectangular',
          locale: 'ko',
          width: Math.min(container.offsetWidth, MAX_BUTTON_WIDTH),
        })
      })
      .catch((error) => {
        if (!ignore && error.message === 'LOAD_FAILED') callbacksRef.current.onLoadError?.()
      })
    return () => {
      ignore = true
    }
  }, [])

  if (!GOOGLE_CLIENT_ID) return null
  return <div ref={containerRef} className={`${styles.button} ${disabled ? styles.disabled : ''}`} aria-busy={disabled} />
}
