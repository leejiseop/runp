const pad = (n) => String(n).padStart(2, '0')

/**
 * 후기 작성일 표시 "2026.10.21"
 * 서버 값은 "2026-10-21T19:20:00+09:00"(한국 시간)이라 앞의 날짜만 잘라 써요 (브라우저 시간대와 상관없이 같은 날짜)
 */
export const formatReviewDate = (isoString) => isoString?.slice(0, 10).replaceAll('-', '.') ?? ''

/** 오늘 날짜 "2026.10.23" (러닝 기록 날짜 표시용) */
export const getTodayDotString = () => {
  const d = new Date()
  return `${d.getFullYear()}.${pad(d.getMonth() + 1)}.${pad(d.getDate())}`
}
