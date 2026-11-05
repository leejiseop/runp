/**
 * 댓글 작성 시각 표시 "10.30 21:10"
 * 서버 값은 "2026-10-30T21:10:00.123+09:00"(한국 시간)이라 후기 날짜(utils/review)처럼 잘라 써요 (브라우저 시간대와 상관없이 같은 값)
 * 예전 댓글은 작성 시각이 없을 수 있어서 그때는 빈 문자열
 */
export const formatCommentTime = (isoString) => {
  if (!isoString) return ''
  const [date, time] = isoString.split('T')
  return `${date.slice(5).replace('-', '.')} ${time.slice(0, 5)}`
}

/** 아바타 글자: 닉네임 마지막 단어의 첫 글자 ("달리는 치타" → "치") */
export const getAvatarInitial = (nickname) => nickname.trim().split(/\s+/).at(-1)?.[0] ?? ''
