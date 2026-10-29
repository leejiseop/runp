import { useState } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { createInquiry } from '@/api/inquiries'
import { Button, Input, TextArea } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { INQUIRY_CONTENT_MAX, INQUIRY_TITLE_MAX } from '@/constants/inquiry'
import { inquiryDetailPath, PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import styles from './InquiryCreatePage.module.css'

/** 민원 작성: 나의 민원 화면 [민원 작성하기]에서 들어와요 (로그인 필요) — POST /api/inquiries */
export default function InquiryCreatePage() {
  const navigate = useNavigate()
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState('')
  const canSubmit = title.trim() && content.trim() && !submitting

  // 로그인 전에 주소로 바로 들어온 경우
  if (!isLoggedIn) return <Navigate to={PATHS.LOGIN} replace />

  const handleSubmit = async (e) => {
    e.preventDefault()
    setSubmitting(true)
    setFormError('')
    try {
      const { inquiryId } = await createInquiry({ title: title.trim(), content: content.trim() })
      // 뒤로 가면 작성 화면이 아니라 나의 민원으로 돌아가도록 작성 화면을 상세로 바꿔요
      navigate(inquiryDetailPath(inquiryId), { replace: true })
    } catch (error) {
      setFormError(getErrorMessage(error, {}, '민원을 등록하지 못했어요. 다시 시도해 주세요.'))
      setSubmitting(false)
    }
  }

  return (
    <>
      <SubHeader title="민원 작성" />
      <form className={styles.form} onSubmit={handleSubmit}>
        <Input
          label="제목"
          placeholder="제목을 입력해 주세요"
          maxLength={INQUIRY_TITLE_MAX}
          value={title}
          onChange={(e) => setTitle(e.target.value)}
        />
        <TextArea
          label="내용"
          placeholder="불편했던 점이나 문의 내용을 자세히 적어주세요."
          maxLength={INQUIRY_CONTENT_MAX}
          value={content}
          onChange={(e) => setContent(e.target.value)}
          hint="답변은 [나의 민원]에서 확인할 수 있어요."
        />
        {formError && (
          <p className={styles.formError} role="alert">
            {formError}
          </p>
        )}
        <Button type="submit" size="lg" fullWidth disabled={!canSubmit}>
          {submitting ? '등록 중…' : '등록하기'}
        </Button>
      </form>
    </>
  )
}
