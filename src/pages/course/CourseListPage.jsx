import { useEffect, useEffectEvent, useRef, useState } from 'react'
import { getCourses } from '@/api/courses'
import { getLocations } from '@/api/locations'
import { Button, EmptyState, Input, PageTitle, SelectSheet } from '@/components/common'
import CourseCard from '@/components/course/CourseCard'
import styles from './CourseListPage.module.css'

// 정렬 값은 서버 CourseSort 와 같은 이름
const SORT_OPTIONS = [
  { value: 'LATEST', label: '최신순' },
  { value: 'COMPLETION', label: '완주 많은 순' },
  { value: 'LIKE', label: '좋아요순' },
  { value: 'REVIEW', label: '후기순' },
]

const ALL_LOCATIONS = '' // 서울 전체 (서버에 locationCode 를 보내지 않음)
const ALL_LOCATIONS_OPTION = { value: ALL_LOCATIONS, label: '서울 전체' }
const MAX_KEYWORD_LENGTH = 30 // 서버 검색어 최대 길이
const SEARCH_DELAY_MS = 300 // 입력이 멈추고 이만큼 지나면 검색

// "한ㄱ"처럼 자음·모음만 친 글자로 끝나면 아직 입력 중이라 검색하지 않음
const endsWithJamo = (text) => /[ㄱ-ㅎㅏ-ㅣ]$/.test(text)

// 서버 코스 → 코스 카드(CourseCard)가 쓰는 모양
const toCard = (course) => ({
  id: course.courseId,
  title: course.courseName,
  district: course.locationName,
  distanceKm: course.distanceM / 1000,
  likes: course.likeCount,
  completions: course.completionCount,
  reviews: course.reviewCount,
  thumbnailUrl: course.courseThumbnail,
  mapSeed: course.courseId, // 썸네일을 못 불러왔을 때 보여줄 예시 경로
})

export default function CourseListPage() {
  // 글자 칠 때마다 서버에 요청하면 서버 힘듦 -> 보이는 글자와 진짜로 보낸 검색어를 따로 듦
  const [keyword, setKeyword] = useState('') // 입력창에 보이는 글자
  const [searchKeyword, setSearchKeyword] = useState('') // 실제로 서버에 보내는 검색어
  const [locationCode, setLocationCode] = useState(ALL_LOCATIONS) // 처음에는 서울 전체 선택(ALL_LOCATION 앞에서 ''로 선언함)
  const [sort, setSort] = useState('LATEST') // 기본 최신순: 방금 만든 코스가 맨 위에 보이도록
  const [locationOptions, setLocationOptions] = useState([ALL_LOCATIONS_OPTION]) // 지역 선택지 목록

  const [courses, setCourses] = useState([]) //받아온 코스들
  const [totalElements, setTotalElements] = useState(0) // totalElements: 현재 검색 필터 조건에 맞는 전체 코스 개수
  const [hasNext, setHasNext] = useState(false) // 다음페이지가 더 있는지
  const [page, setPage] = useState(0) // 마지막으로 불러온 페이지 번호
  const [status, setStatus] = useState('loading') // loading | refreshing | idle | error | loadingMore | moreError
  // 첫 코스 목록 요청 중 | 조건을 바꿔서 새로 불러오는 중 | 요청을 완료한 정상 상태 | 첫 목록 요청 실패 | 다음 페이지 요청 중 | 다음 페이지 요청 실패
  const sentinelRef = useRef(null) // 무한 스크롤 감시용 HTMl 요소
  const requestIdRef = useRef(0) // 검색 조건이 바뀔 때마다 +1 → 이전 조건으로 보낸 요청의 응답은 버림

  // 자치구 목록은 처음 한 번만 불러옴(못 불러오면 '서울 전체'만 보임)
  useEffect(() => {
    // false: 나중에도착한 서버 응답을 사용해도 되는 상태
    let ignore = false // 서버 응답을 사용해도 되는지 구분하려고 만든 변수
    getLocations()
        // 서버 요청이 성공하면 실행됨, 응답 객체에서 lcoations라는 이름의 배열을 꺼냄
        .then(({ locations }) => {
          if (ignore) return
          const options = locations.map((location) => ({ value: location.locationCode, label: location.locationName }))
          setLocationOptions([ALL_LOCATIONS_OPTION, ...options])
        })
        .catch(() => {})
    return () => {
      ignore = true
    }
  }, [])

  // 코스 목록 요청. page 0 이면 목록을 새로 바꾸고, 아니면 아래에 이어 붙임
  const fetchCourses = (nextPage) => {
    const requestId = nextPage === 0 ? ++requestIdRef.current : requestIdRef.current
    const isLatest = () => requestId === requestIdRef.current

    getCourses({ keyword: searchKeyword, locationCode, sort, page: nextPage })
        .then((data) => {
          if (!isLatest()) return
          setCourses((prev) => {
            if (nextPage === 0) return data.courses
            // 스크롤하는 사이 새 코스가 등록되면 같은 코스가 한 번 더 올 수 있어서 뺌
            const loadedIds = new Set(prev.map((course) => course.courseId))
            return [...prev, ...data.courses.filter((course) => !loadedIds.has(course.courseId))]
          })
          setTotalElements(data.totalElements)
          setHasNext(data.hasNext)
          setPage(data.page)
          setStatus('idle')
        })
        .catch(() => isLatest() && setStatus(nextPage === 0 ? 'error' : 'moreError'))
  }

  // 검색어·자치구·정렬이 바뀌면 첫 페이지부터 다시 불러옴
  const fetchFirstPage = useEffectEvent(() => fetchCourses(0))
  useEffect(() => {
    fetchFirstPage()
  }, [searchKeyword, locationCode, sort])

  // 검색어는 입력이 0.3초 멈추면 반영 (글자마다 서버에 요청하지 않도록)
  useEffect(() => {
    const next = keyword.trim()
    if (next === searchKeyword || endsWithJamo(next)) return
    const timer = setTimeout(() => {
      setSearchKeyword(next)
      setStatus('refreshing')
    }, SEARCH_DELAY_MS)
    return () => clearTimeout(timer)
  }, [keyword, searchKeyword])

  // 자치구·정렬을 바꾸면 새 결과가 올 때까지 이전 목록을 흐리게 보여줌
  const changeLocation = (value) => {
    if (value === locationCode) return
    setLocationCode(value)
    setStatus('refreshing')
  }

  const changeSort = (value) => {
    if (value === sort) return
    setSort(value)
    setStatus('refreshing')
  }

  const resetFilters = () => {
    setKeyword('')
    if (!searchKeyword && locationCode === ALL_LOCATIONS) return
    setSearchKeyword('')
    setLocationCode(ALL_LOCATIONS)
    setStatus('refreshing')
  }

  const retryFirstPage = () => {
    setStatus('loading')
    fetchCourses(0)
  }

  const loadMore = () => {
    setStatus('loadingMore')
    fetchCourses(page + 1)
  }

  // 불러오는 중이 아닐 때만 맨 아래를 지켜봄. 맨 아래가 보이면 다음 페이지를 불러옴
  const onSentinelVisible = useEffectEvent(loadMore)
  useEffect(() => {
    if (!hasNext || status !== 'idle' || !sentinelRef.current) return
    const observer = new IntersectionObserver(([entry]) => entry.isIntersecting && onSentinelVisible())
    observer.observe(sentinelRef.current)
    return () => observer.disconnect()
  }, [hasNext, status])

  const showList = status !== 'loading' && status !== 'error'

  return (
      <>
        <PageTitle title="코스 목록" description="러너들이 만든 코스를 둘러보세요." />
        <div className={styles.controls}>
          <Input
              type="search"
              leftIcon="search"
              placeholder="코스 이름 검색"
              aria-label="코스 이름 검색"
              maxLength={MAX_KEYWORD_LENGTH}
              value={keyword}
              onChange={(e) => setKeyword(e.target.value)}
          />
          <div className={styles.filters}>
            <SelectSheet
                title="지역 선택"
                options={locationOptions}
                value={locationCode}
                onChange={changeLocation}
                className={styles.region}
            />
            <SelectSheet title="정렬" options={SORT_OPTIONS} value={sort} onChange={changeSort} className={styles.sort} />
          </div>
        </div>

        {status === 'loading' && <p className={styles.status}>코스를 불러오는 중이에요…</p>}

        {status === 'error' && (
            <EmptyState
                icon="list"
                title="코스를 불러오지 못했어요"
                action={
                  <Button variant="outline" size="sm" onClick={retryFirstPage}>
                    다시 시도
                  </Button>
                }
            />
        )}

        {showList && (
            <p className={styles.count}>
              코스 <strong>{totalElements}</strong>개
            </p>
        )}

        {showList && courses.length === 0 && status !== 'refreshing' && (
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
        )}

        {showList && courses.length > 0 && (
            <ul className={`${styles.grid} ${status === 'refreshing' ? styles.refreshing : ''}`}>
              {courses.map((course) => (
                  <li key={course.courseId}>
                    <CourseCard course={toCard(course)} />
                  </li>
              ))}
            </ul>
        )}

        {hasNext && <div ref={sentinelRef} className={styles.sentinel} />}
        {status === 'loadingMore' && <p className={styles.status}>더 불러오는 중이에요…</p>}
        {status === 'moreError' && (
            <Button variant="ghost" fullWidth onClick={loadMore}>
              더 불러오지 못했어요. 다시 시도
            </Button>
        )}
      </>
  )
}