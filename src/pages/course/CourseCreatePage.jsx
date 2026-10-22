import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Input, MapThumbnail, PageTitle, Tabs, TextArea } from '@/components/common'
import { PATHS } from '@/constants/navigation'
import styles from './CourseCreatePage.module.css'

const LEVELS = [
  { value: 'EASY', label: '쉬움' },
  { value: 'NORMAL', label: '보통' },
  { value: 'HARD', label: '어려움' },
]

export default function CourseCreatePage() {
  const navigate = useNavigate()
  const [form, setForm] = useState({ title: '', level: 'NORMAL', description: '' })
  const update = (key) => (value) => setForm((prev) => ({ ...prev, [key]: value }))

  const handleSubmit = (e) => {
    e.preventDefault()
    // TODO: POST /api/courses
    navigate(PATHS.COURSE_LIST)
  }

  return (
    <>
      <PageTitle title="코스 만들기" description="지도에 경로를 그리고 나만의 러닝 코스를 등록해요." />
      <form className={styles.form} onSubmit={handleSubmit}>
        <div className={styles.map}>
          <MapThumbnail seed={1} height={200}>
            <div className={styles.mapOverlay}>
              <Button variant="white" size="sm" leftIcon="edit">
                경로 그리기
              </Button>
            </div>
          </MapThumbnail>
        </div>
        <Input
          label="코스 이름"
          placeholder="예) 여의도 한강공원 5km"
          maxLength={30}
          value={form.title}
          onChange={(e) => update('title')(e.target.value)}
        />
        <div className={styles.group}>
          <span className={styles.label}>난이도</span>
          <Tabs items={LEVELS} value={form.level} onChange={update('level')} ariaLabel="난이도" />
        </div>
        <TextArea
          label="코스 소개"
          placeholder="코스의 특징, 주의할 점 등을 적어주세요."
          maxLength={300}
          value={form.description}
          onChange={(e) => update('description')(e.target.value)}
        />
        <Button type="submit" size="lg" fullWidth disabled={!form.title.trim()}>
          코스 등록하기
        </Button>
      </form>
    </>
  )
}
