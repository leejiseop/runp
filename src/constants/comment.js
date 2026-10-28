// 모임 댓글 규칙 (서버 댓글 API 명세와 같은 값)
export const COMMENT_MAX_LENGTH = 100 // 내용 1~100자
export const COMMENT_PAGE_SIZE = 20 // 목록 한 번에 불러오는 개수 (서버 최대 50)

// 서버가 오류 코드 대신 화면 문구(예: "모임 참가자만 이용할 수 있습니다.")를 보내서, 상태 코드로 문구를 정해요.
// 여기 없는 403·404 는 서버 문구를 그대로 보여줘요 (components/meeting/CommentSection 의 toCommentError)
export const COMMENT_ERROR_MESSAGES = {
  400: `댓글은 1~${COMMENT_MAX_LENGTH}자로 입력해 주세요.`,
  401: '로그인이 필요해요. 다시 로그인해 주세요.',
}

// TODO: 서버 댓글 응답에 작성자 닉네임·작성 시각이 생기면 화면에 보여주기 (지금은 memberId 만 와요)
export const getCommentAuthorName = (memberId, mine) => (mine ? '나' : `참가자 #${memberId}`)
