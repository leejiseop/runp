import client from './client'

/**
 * 비밀번호 변경 (로그인 필요) — runp-api MemberController.changePassword
 * 성공하면 204(본문 없음)라 돌려주는 값은 없어요.
 * 현재 비밀번호가 틀리거나 새 비밀번호가 현재와 같으면 400 + 화면에 보여줄 message 가 와요.
 * (서버가 401 대신 400 을 쓰는 이유: 401 이면 authInterceptor 가 토큰 만료로 보고 재발급을 시도해요)
 * @param body  { currentPassword, newPassword }
 */
export const changePassword = (body) => client.patch('/api/members/me/password', body)
