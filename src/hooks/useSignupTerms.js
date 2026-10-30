import { useEffect, useState } from 'react'
import { getTerms } from '@/api/terms'
import { CONSENT_TERMS_KEYS, TERMS } from '@/constants/terms'

/**
 * 동의 항목 약관(개인정보 처리방침 제외)의 최신 개정본을 불러와요 — GET /api/terms/{type}
 * 아직 등록되지 않은 약관(404)은 빼요. 서버가 등록되지 않은 약관 동의를 거절하기 때문이에요.
 * 그 밖의 오류가 하나라도 나면 필수 여부를 알 수 없으니 실패로 봐요.
 * @returns [{ key, type, title, mandatory }]
 */
const loadSignupTerms = async () => {
  const results = await Promise.allSettled(CONSENT_TERMS_KEYS.map((key) => getTerms(TERMS[key].type)))
  if (results.some((result) => result.status === 'rejected' && result.reason?.status !== 404)) {
    throw new Error('약관을 불러오지 못했어요')
  }
  return results.flatMap((result, i) =>
    result.status === 'fulfilled'
      ? [{ key: CONSENT_TERMS_KEYS[i], type: result.value.type, title: result.value.title, mandatory: result.value.mandatory }]
      : [],
  )
}

/**
 * 회원가입 약관 동의 목록 — 필수/선택은 서버 값(terms_revision.is_mandatory)을 따라요
 * @returns { terms, status, retry }  status: loading | idle | error
 */
export default function useSignupTerms() {
  const [terms, setTerms] = useState([])
  const [status, setStatus] = useState('loading')

  const applyTerms = (list) => {
    setTerms(list)
    setStatus('idle')
  }

  // StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요
  useEffect(() => {
    let ignore = false
    loadSignupTerms()
      .then((list) => !ignore && applyTerms(list))
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [])

  const retry = () => {
    setStatus('loading')
    loadSignupTerms()
      .then(applyTerms)
      .catch(() => setStatus('error'))
  }

  return { terms, status, retry }
}
