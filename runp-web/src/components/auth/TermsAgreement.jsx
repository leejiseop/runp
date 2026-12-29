import { useState } from 'react'
import { Button, Checkbox, Modal } from '@/components/common'
import TermsDocument from '@/components/terms/TermsDocument'
import { PRIVACY_POLICY_KEY, TERMS } from '@/constants/terms'
import styles from './TermsAgreement.module.css'

/**
 * 회원가입 약관 동의: [전체 동의] + 약관별 동의. [보기]를 누르면 본문을 모달로 보여줘요.
 * (약관 화면으로 이동하면 입력하던 회원가입 내용이 사라지기 때문에 모달로 열어요)
 * 개인정보 처리방침은 동의 항목이 아니라서 체크박스 없이 [보기]만 있어요.
 * @param terms     동의 항목 약관 [{ key, type, title, mandatory }] (useSignupTerms)
 * @param status    약관 불러오기 상태: loading | idle | error
 * @param onRetry   불러오기 다시 시도
 * @param agreed    동의한 약관 key 목록 (예: ['service', 'location'])
 * @param onChange  (agreed) => void
 */
export default function TermsAgreement({ terms, status, onRetry, agreed, onChange }) {
  const [opened, setOpened] = useState(null) // 본문을 보고 있는 약관 { type, title }
  const allKeys = terms.map((item) => item.key)
  const allAgreed = allKeys.length > 0 && allKeys.every((key) => agreed.includes(key))
  const privacyPolicy = TERMS[PRIVACY_POLICY_KEY]

  const toggle = (key, checked) => onChange(checked ? [...agreed, key] : agreed.filter((k) => k !== key))

  return (
    <div className={styles.wrap}>
      {status === 'loading' && <p className={styles.status}>약관을 불러오는 중이에요…</p>}
      {status === 'error' && (
        <div className={styles.status}>
          <p>약관을 불러오지 못했어요</p>
          <Button variant="outline" size="sm" onClick={onRetry}>
            다시 시도
          </Button>
        </div>
      )}
      {status === 'idle' && terms.length > 0 && (
        <>
          <div className={styles.all}>
            <Checkbox label="약관 전체 동의" checked={allAgreed} onChange={(checked) => onChange(checked ? allKeys : [])} />
          </div>
          <ul className={styles.list}>
            {terms.map((item) => (
              <li key={item.key} className={styles.item}>
                <Checkbox
                  label={`(${item.mandatory ? '필수' : '선택'}) ${item.title}`}
                  checked={agreed.includes(item.key)}
                  onChange={(checked) => toggle(item.key, checked)}
                />
                <button type="button" className={styles.view} onClick={() => setOpened(item)}>
                  보기
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
      <div className={styles.policy}>
        <span>가입하면 개인정보 처리방침이 적용돼요</span>
        <button type="button" className={styles.view} onClick={() => setOpened(privacyPolicy)}>
          보기
        </button>
      </div>

      <Modal open={Boolean(opened)} onClose={() => setOpened(null)} title={opened?.title} size="full">
        {opened && <TermsDocument key={opened.type} type={opened.type} />}
      </Modal>
    </div>
  )
}
