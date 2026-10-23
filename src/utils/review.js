const pad = (n) => String(n).padStart(2, '0')

/** 리뷰 별점 평균 (리뷰가 없으면 null) */
export const getAverageRating = (reviews) => {
  if (reviews.length === 0) return null
  const total = reviews.reduce((sum, review) => sum + review.rating, 0)
  return total / reviews.length
}

/** 오늘 날짜 "2026.10.23" (리뷰 작성일 표시용) */
export const getTodayDotString = () => {
  const d = new Date()
  return `${d.getFullYear()}.${pad(d.getMonth() + 1)}.${pad(d.getDate())}`
}
