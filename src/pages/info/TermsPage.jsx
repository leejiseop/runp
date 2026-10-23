import { useParams } from 'react-router-dom'
import { Card, EmptyState } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { TERMS } from '@/constants/terms'
import styles from './InfoDocument.module.css'

export default function TermsPage() {
  const { type } = useParams()
  const terms = TERMS[type]

  if (!terms) {
    return (
      <>
        <SubHeader title="약관" />
        <EmptyState icon="file" title="존재하지 않는 약관이에요" />
      </>
    )
  }

  return (
    <>
      <SubHeader title={terms.title} />
      <Card className={styles.document}>
        <p className={styles.meta}>시행일 {terms.effectiveDate}</p>
        {terms.sections.map((section) => (
          <section key={section.heading}>
            <h2 className={styles.heading}>{section.heading}</h2>
            <p className={styles.body}>{section.body}</p>
          </section>
        ))}
      </Card>
    </>
  )
}
