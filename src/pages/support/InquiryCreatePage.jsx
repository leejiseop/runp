import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Input, TextArea } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { PATHS } from '@/constants/navigation'
import styles from './InquiryCreatePage.module.css'

export default function InquiryCreatePage() {
  const navigate = useNavigate()
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const canSubmit = title.trim() && content.trim()

  const handleSubmit = (e) => {
    e.preventDefault()
    // TODO: POST /api/inquiries
    navigate(PATHS.INQUIRIES, { replace: true })
  }

  return (
    <>
      <SubHeader title="민원 작성" />
      <form className={styles.form} onSubmit={handleSubmit}>
        <Input label="제목" placeholder="제목을 입력해 주세요" maxLength={50} value={title} onChange={(e) => setTitle(e.target.value)} />
        <TextArea
          label="내용"
          placeholder="불편했던 점이나 문의 내용을 자세히 적어주세요."
          maxLength={1000}
          value={content}
          onChange={(e) => setContent(e.target.value)}
          hint="답변은 [나의 민원]에서 확인할 수 있어요."
        />
        <Button type="submit" size="lg" fullWidth disabled={!canSubmit}>
          등록하기
        </Button>
      </form>
    </>
  )
}
