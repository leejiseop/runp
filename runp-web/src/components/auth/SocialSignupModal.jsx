import { useState } from 'react'
import { Button, Modal } from '@/components/common'
import TermsAgreement from '@/components/auth/TermsAgreement'
import { TERMS } from '@/constants/terms'
import useSignupTerms from '@/hooks/useSignupTerms'
import styles from './SocialLogin.module.css'

/** 소셜 계정으로 처음 로그인할 때 받는 약관 동의 (회원가입 화면과 같은 약관·필수 여부) */
export default function SocialSignupModal({ submitting, error, onClose, onSubmit }) {
  const [agreed, setAgreed] = useState([]) // 동의한 약관 key 목록
  const signupTerms = useSignupTerms()
  // 필수 약관을 모두 동의해야 가입할 수 있어요. 약관을 불러오기 전에는 필수 여부를 몰라서 막아요.
  const requiredAgreed =
    signupTerms.status === 'idle' &&
    signupTerms.terms.filter((item) => item.mandatory).every((item) => agreed.includes(item.key))

  return (
    <Modal
      open
      onClose={onClose}
      title="약관에 동의하고 시작해요"
      footer={
        <Button
          size="lg"
          fullWidth
          disabled={!requiredAgreed || submitting}
          onClick={() => onSubmit(agreed.map((key) => TERMS[key].type))} // 서버 TermsType 값으로 보내요 (예: 'SERVICE')
        >
          {submitting ? '가입 중…' : '동의하고 가입하기'}
        </Button>
      }
    >
      <div className={styles.modalBody}>
        <p className={styles.modalText}>처음 로그인한 계정이에요. 약관에 동의하면 바로 가입하고 로그인해요.</p>
        <TermsAgreement
          terms={signupTerms.terms}
          status={signupTerms.status}
          onRetry={signupTerms.retry}
          agreed={agreed}
          onChange={setAgreed}
        />
        {error && (
          <p className={styles.error} role="alert">
            {error}
          </p>
        )}
      </div>
    </Modal>
  )
}
