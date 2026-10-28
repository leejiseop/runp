import { useEffect, useState } from 'react'
import { getTags } from '@/api/tags'

// 태그는 잘 바뀌지 않아서 한 번 받은 목록을 화면끼리 같이 써요 (코스 확인 화면 · 리뷰 작성 폼)
// 실패하면 비워 둬서 다음에 다시 요청해요
let tagRequest = null
let cachedCategories = null

const loadTagCategories = () => {
  tagRequest ??= getTags()
    .then(({ categories }) => (cachedCategories = categories))
    .catch((error) => {
      tagRequest = null
      throw error
    })
  return tagRequest
}

/**
 * 태그 카테고리 목록 (GET /api/tags)
 *   const { categories, status, retry } = useTagCategories()
 * @returns categories: [{ category, name, tags: [{ tagId, name }] }], status: loading | idle | error
 */
export default function useTagCategories() {
  const [categories, setCategories] = useState(cachedCategories ?? [])
  const [status, setStatus] = useState(cachedCategories ? 'idle' : 'loading')
  const [attempt, setAttempt] = useState(0) // 다시 시도할 때마다 +1 → 아래 effect 가 다시 불러와요

  useEffect(() => {
    let ignore = false
    loadTagCategories()
      .then((list) => {
        if (ignore) return
        setCategories(list)
        setStatus('idle')
      })
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [attempt])

  const retry = () => {
    setStatus('loading')
    setAttempt((n) => n + 1)
  }

  return { categories, status, retry }
}
