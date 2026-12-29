import { useEffect, useState } from 'react'
import { getTerms } from '@/api/terms'
import { Button, EmptyState } from '@/components/common'
import { TERMS, termsKeyOf } from '@/constants/terms'
import styles from './TermsDocument.module.css'

/**
 * 약관 본문: 화면에 생길 때 GET /api/terms/{type} 로 최신 개정본을 불러와 보여줘요
 * 약관 화면(TermsPage)과 회원가입 약관 모달(TermsAgreement)에서 같이 써요.
 * @param type  서버 TermsType (예: 'SERVICE')
 */
export default function TermsDocument({ type }) {
  const [terms, setTerms] = useState(null)
  const [status, setStatus] = useState('loading') // loading | idle | notFound | error

  const applyTerms = (data) => {
    setTerms(data)
    setStatus('idle')
  }
  const applyError = (error) => setStatus(error.status === 404 ? 'notFound' : 'error')

  // StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요
  useEffect(() => {
    let ignore = false
    getTerms(type)
      .then((data) => !ignore && applyTerms(data))
      .catch((error) => !ignore && applyError(error))
    return () => {
      ignore = true
    }
  }, [type])

  const retry = () => {
    setStatus('loading')
    getTerms(type).then(applyTerms).catch(applyError)
  }

  if (status === 'loading') return <p className={styles.status}>약관을 불러오는 중이에요…</p>

  // 아직 등록되지 않은 약관 (관리자가 약관을 만들기 전)
  if (status === 'notFound') return <EmptyState icon="file" title="아직 등록되지 않은 약관이에요" />

  if (status === 'error') {
    return (
      <EmptyState
        icon="file"
        title="약관을 불러오지 못했어요"
        action={
          <Button variant="outline" size="sm" onClick={retry}>
            다시 시도
          </Button>
        }
      />
    )
  }

  // 개인정보 처리방침처럼 동의 항목이 아닌 문서는 필수/선택을 보여주지 않아요
  const isConsent = TERMS[termsKeyOf(terms.type)]?.consent

  return (
    <div className={styles.document}>
      <p className={styles.meta}>
        버전 {terms.version}
        {isConsent && ` · ${terms.mandatory ? '필수' : '선택'}`}
      </p>
      <p className={styles.body}>{terms.content}</p>
    </div>
  )
}
