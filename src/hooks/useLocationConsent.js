import { useEffect, useState } from 'react'
import { agreeTerms, getMyConsents } from '@/api/terms'
import useAuthStore from '@/stores/useAuthStore'

/** 서버 동의 내역에서 위치기반서비스 약관 한 줄을 꺼내요. 약관이 아직 등록되지 않았으면 undefined */
const loadLocationConsent = async () => {
  const { consents } = await getMyConsents()
  return consents.find((consent) => consent.type === 'LOCATION')
}

/**
 * 위치기반서비스 이용약관 동의 여부 — GPS 코스 생성, 모임 러닝처럼 위치를 쓰는 기능 전에 확인해요
 * 브라우저의 위치 권한 허용은 약관 동의가 아니라서, 우리 서비스 동의를 먼저 받고 그다음에 위치를 읽어요.
 * 로그인 전에는 동의를 저장할 수 없어서 확인하지 않아요 (status: 'loggedOut').
 *
 * @returns { status, agree, retry }
 *   status: loading | agreed | needed | error | loggedOut
 *           agreed — 최신 개정본에 동의 중이거나, 위치기반서비스 약관이 아직 등록되지 않음(동의할 약관이 없음)
 *   agree:  () => Promise<string | null>  동의를 저장하고, 실패하면 화면에 보여줄 문구를 돌려줘요
 *   retry:  불러오기 다시 시도
 */
export default function useLocationConsent() {
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  const [consent, setConsent] = useState(null)
  const [status, setStatus] = useState('loading')

  const applyConsent = (data) => {
    setConsent(data ?? null)
    setStatus(!data || data.agreed ? 'agreed' : 'needed')
  }

  // StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요
  useEffect(() => {
    if (!isLoggedIn) return
    let ignore = false
    loadLocationConsent()
      .then((data) => !ignore && applyConsent(data))
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [isLoggedIn])

  const retry = () => {
    setStatus('loading')
    loadLocationConsent()
      .then(applyConsent)
      .catch(() => setStatus('error'))
  }

  // POST /api/users/me/consents — 409(다른 기기에서 이미 동의)는 성공으로 봐요
  const agree = async () => {
    try {
      await agreeTerms([consent.termsRevisionId])
      setStatus('agreed')
      return null
    } catch (error) {
      if (error.status === 409) {
        setStatus('agreed')
        return null
      }
      if (error.status === 400) {
        // 그 사이 약관이 새 버전으로 바뀐 경우: 새 버전을 불러와 다시 동의받아요
        retry()
        return '약관이 새 버전으로 바뀌었어요. 바뀐 내용을 확인하고 다시 동의해 주세요.'
      }
      return '동의를 저장하지 못했어요. 다시 시도해 주세요.'
    }
  }

  return { status: isLoggedIn ? status : 'loggedOut', agree, retry }
}
