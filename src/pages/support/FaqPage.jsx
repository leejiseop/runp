import { Accordion } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { FAQS } from '@/mocks/support'
import styles from './FaqPage.module.css'

export default function FaqPage() {
  return (
    <>
      <SubHeader title="자주 묻는 질문" />
      <div className={styles.faqList}>
        {FAQS.map((faq) => (
          <Accordion key={faq.id} title={`Q. ${faq.question}`}>
            <p className={styles.answer}>{faq.answer}</p>
          </Accordion>
        ))}
      </div>
    </>
  )
}
