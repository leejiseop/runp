import { useState } from 'react'
import { Checkbox, Modal } from '@/components/common'
import { TERMS, TERMS_KEYS } from '@/constants/terms'
import styles from './TermsAgreement.module.css'

/**
 * 회원가입 약관 동의: [전체 동의] + 약관별 동의. [보기]를 누르면 본문을 모달로 보여줘요.
 * (약관 화면으로 이동하면 입력하던 회원가입 내용이 사라지기 때문에 모달로 열어요)
 * @param agreed    동의한 약관 key 목록 (예: ['service', 'location'])
 * @param onChange  (agreed) => void
 */
export default function TermsAgreement({ agreed, onChange }) {
  const [openKey, setOpenKey] = useState(null)
  const allAgreed = TERMS_KEYS.every((key) => agreed.includes(key))
  const opened = openKey ? TERMS[openKey] : null

  const toggle = (key, checked) => onChange(checked ? [...agreed, key] : agreed.filter((k) => k !== key))

  return (
    <div className={styles.wrap}>
      <div className={styles.all}>
        <Checkbox label="약관 전체 동의" checked={allAgreed} onChange={(checked) => onChange(checked ? TERMS_KEYS : [])} />
      </div>
      <ul className={styles.list}>
        {TERMS_KEYS.map((key) => (
          <li key={key} className={styles.item}>
            <Checkbox
              label={`(${TERMS[key].required ? '필수' : '선택'}) ${TERMS[key].title}`}
              checked={agreed.includes(key)}
              onChange={(checked) => toggle(key, checked)}
            />
            <button type="button" className={styles.view} onClick={() => setOpenKey(key)}>
              보기
            </button>
          </li>
        ))}
      </ul>

      <Modal open={Boolean(opened)} onClose={() => setOpenKey(null)} title={opened?.title} size="full">
        {opened && (
          <div className={styles.document}>
            <p className={styles.meta}>시행일 {opened.effectiveDate}</p>
            {opened.sections.map((section) => (
              <section key={section.heading}>
                <h3 className={styles.heading}>{section.heading}</h3>
                <p className={styles.body}>{section.body}</p>
              </section>
            ))}
          </div>
        )}
      </Modal>
    </div>
  )
}
