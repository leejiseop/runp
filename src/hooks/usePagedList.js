import { useEffect, useEffectEvent, useRef, useState } from 'react'

/**
 * page 방식(page·size·totalPages) 목록의 무한 스크롤 — 공지 목록, 나의 민원 목록에서 써요
 * 화면에 생길 때 첫 페이지를 불러오고, 맨 아래(sentinelRef 를 단 요소)가 보이면 다음 페이지를 이어 붙여요.
 * (차단 목록은 cursor 방식이라 BlockListPage 에 따로 있어요)
 *
 * @param fetchPage  ({ page }) => Promise<{ [listKey]: [], page, totalPages, totalElements }>
 * @param listKey    응답에서 목록이 든 칸 이름 (예: 'notices')
 * @param idKey      항목 id 칸 이름. 그 사이 새 글이 생겨 페이지가 밀려도 같은 항목이 두 번 붙지 않게 걸러요
 * @returns { items, totalElements, hasNext, status, retry, loadMore, sentinelRef }
 *          status: loading | idle | error | loadingMore | moreError
 */
export default function usePagedList(fetchPage, { listKey, idKey }) {
  const [items, setItems] = useState([])
  const [nextPage, setNextPage] = useState(0)
  const [hasNext, setHasNext] = useState(false)
  const [totalElements, setTotalElements] = useState(0)
  const [status, setStatus] = useState('loading')
  const sentinelRef = useRef(null)

  const applyPage = (data, { append }) => {
    const list = data[listKey]
    setItems((prev) => {
      if (!append) return list
      const seen = new Set(prev.map((item) => item[idKey]))
      return [...prev, ...list.filter((item) => !seen.has(item[idKey]))]
    })
    setNextPage(data.page + 1)
    setHasNext(data.page + 1 < data.totalPages)
    setTotalElements(data.totalElements)
    setStatus('idle')
  }

  // 첫 페이지 (StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요)
  const loadFirstPage = useEffectEvent((isIgnored) => {
    fetchPage({ page: 0 })
      .then((data) => !isIgnored() && applyPage(data, { append: false }))
      .catch(() => !isIgnored() && setStatus('error'))
  })
  useEffect(() => {
    let ignore = false
    loadFirstPage(() => ignore)
    return () => {
      ignore = true
    }
  }, [])

  const retry = () => {
    setStatus('loading')
    fetchPage({ page: 0 })
      .then((data) => applyPage(data, { append: false }))
      .catch(() => setStatus('error'))
  }

  const loadMore = () => {
    setStatus('loadingMore')
    fetchPage({ page: nextPage })
      .then((data) => applyPage(data, { append: true }))
      .catch(() => setStatus('moreError'))
  }

  // 불러오는 중이 아닐 때만 맨 아래를 지켜봐요
  const onSentinelVisible = useEffectEvent(loadMore)
  useEffect(() => {
    if (!hasNext || status !== 'idle' || !sentinelRef.current) return
    const observer = new IntersectionObserver(([entry]) => entry.isIntersecting && onSentinelVisible())
    observer.observe(sentinelRef.current)
    return () => observer.disconnect()
  }, [hasNext, status])

  return { items, totalElements, hasNext, status, retry, loadMore, sentinelRef }
}
