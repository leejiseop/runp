import { useParams } from 'react-router-dom'
import { Card, EmptyState } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import TermsDocument from '@/components/terms/TermsDocument'
import { TERMS } from '@/constants/terms'

/** 약관 상세 (로그인 없이 볼 수 있어요). 주소의 key(service 등)를 서버 TermsType 으로 바꿔 불러와요 */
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
      <Card>
        {/* key: 약관을 바꿔 이동하면 새로 불러와요 */}
        <TermsDocument key={terms.type} type={terms.type} />
      </Card>
    </>
  )
}
