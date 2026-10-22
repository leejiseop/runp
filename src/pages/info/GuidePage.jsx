import { useSearchParams } from 'react-router-dom'
import { Card, Tabs } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { GUIDE_TABS } from '@/constants/guide'
import styles from './InfoDocument.module.css'

export default function GuidePage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const current = GUIDE_TABS.find((t) => t.value === searchParams.get('tab')) ?? GUIDE_TABS[0]

  return (
    <>
      <SubHeader title="이용안내" />
      <div className={styles.tabs}>
        <Tabs
          items={GUIDE_TABS}
          value={current.value}
          onChange={(tab) => setSearchParams({ tab }, { replace: true })}
          ariaLabel="이용안내"
        />
      </div>
      <Card className={styles.document}>
        {current.sections.map((section) => (
          <section key={section.heading}>
            <h2 className={styles.heading}>{section.heading}</h2>
            <p className={styles.body}>{section.body}</p>
          </section>
        ))}
      </Card>
    </>
  )
}
