import { useState } from 'react'
import { Button, EmptyState, Input, PageTitle, SelectSheet } from '@/components/common'
import CourseCard from '@/components/course/CourseCard'
import { ALL_REGIONS, REGION_OPTIONS } from '@/constants/regions'
import useCourseStore from '@/stores/useCourseStore'
import useReviewStore from '@/stores/useReviewStore'
import styles from './CourseListPage.module.css'

const SORT_OPTIONS = [
  { value: 'COMPLETIONS', label: '완주 수 많은 순' },
  { value: 'LIKES', label: '좋아요 많은 순' },
  { value: 'REVIEWS', label: '후기 많은 순' },
  { value: 'LATEST', label: '최신 등록순' },
]

// TODO: API 연동 시 GET /api/courses?keyword=&region=&sort= 로 교체
const searchCourses = ({ courses, keyword, region, sort, reviews }) => {
  const q = keyword.trim()
  const reviewCountOf = (course) => reviews.filter((review) => review.courseId === course.id).length

  const sorters = {
    COMPLETIONS: (a, b) => b.completions - a.completions,
    LIKES: (a, b) => b.likes - a.likes,
    REVIEWS: (a, b) => reviewCountOf(b) - reviewCountOf(a),
    LATEST: (a, b) => b.createdAt.localeCompare(a.createdAt),
  }

  return courses.filter((course) => (region === ALL_REGIONS || course.district === region) && (!q || course.title.includes(q)))
    .sort(sorters[sort])
}

export default function CourseListPage() {
  const [keyword, setKeyword] = useState('')
  const [region, setRegion] = useState(ALL_REGIONS)
  const [sort, setSort] = useState('LATEST') // 기본 최신순: 방금 만든 코스가 맨 위에 보이도록
  const allCourses = useCourseStore((state) => state.courses)
  const reviews = useReviewStore((state) => state.reviews)
  const courses = searchCourses({ courses: allCourses, keyword, region, sort, reviews })

  const resetFilters = () => {
    setKeyword('')
    setRegion(ALL_REGIONS)
  }

  return (
    <>
      <PageTitle title="코스 목록" description="러너들이 만든 코스를 둘러보세요." />
      <div className={styles.controls}>
        <Input
          type="search"
          leftIcon="search"
          placeholder="코스 이름 검색"
          aria-label="코스 이름 검색"
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
        />
        <div className={styles.filters}>
          <SelectSheet title="지역 선택" options={REGION_OPTIONS} value={region} onChange={setRegion} className={styles.region} />
          <SelectSheet title="정렬" options={SORT_OPTIONS} value={sort} onChange={setSort} className={styles.sort} />
        </div>
      </div>

      <p className={styles.count}>
        코스 <strong>{courses.length}</strong>개
      </p>

      {courses.length === 0 ? (
        <EmptyState
          icon="search"
          title="조건에 맞는 코스가 없어요"
          description="검색어나 지역을 바꿔보세요."
          action={
            <Button variant="outline" size="sm" onClick={resetFilters}>
              필터 초기화
            </Button>
          }
        />
      ) : (
        <ul className={styles.grid}>
          {courses.map((course) => (
            <li key={course.id}>
              <CourseCard course={course} />
            </li>
          ))}
        </ul>
      )}
    </>
  )
}
