import client from './client'

/**
 * 아이디 찾기 · 비밀번호 찾기 (로그인 없이 불러요) — runp-api AccountRecoveryController
 * 본인 확인은 가입한 이메일로 받은 6자리 인증번호로 해요. 인증번호는 5분 동안 쓸 수 있고 5번 틀리면 다시 받아야 해요.
 *
 * 인증번호 받기는 가입된 이메일인지와 상관없이 항상 같은 응답이에요 (가입 여부를 알려주지 않아요).
 * 실패하면 400(인증번호가 틀림·만료 등) 또는 429(1분 안에 다시 받기, 하루 10번 초과) + 화면에 보여줄 message 가 와요.
 */

/**
 * 아이디 찾기 — 인증번호 받기
 * @param body  { email }
 * @returns { expiresIn, resendAvailableIn }  인증번호 유효 시간, [다시 받기]까지 기다릴 시간 (초)
 */
export const sendFindLoginIdCode = (body) => client.post('/api/auth/find-login-id/code', body)

/**
 * 아이디 찾기 — 인증번호 확인
 * @param body  { email, code }
 * @returns { loginId }
 */
export const findLoginId = (body) => client.post('/api/auth/find-login-id', body)

/**
 * 비밀번호 찾기 — 인증번호 받기 (아이디와 이메일이 같은 회원의 것일 때만 메일이 가요)
 * @param body  { loginId, email }
 * @returns { expiresIn, resendAvailableIn }
 */
export const sendPasswordResetCode = (body) => client.post('/api/auth/password-reset/code', body)

/**
 * 비밀번호 찾기 — 인증번호 확인
 * @param body  { email, code }
 * @returns { resetToken, expiresIn }  새 비밀번호를 저장할 때 resetToken 을 보내요 (10분, 한 번만 쓸 수 있어요)
 */
export const verifyPasswordResetCode = (body) => client.post('/api/auth/password-reset/verify', body)

/**
 * 비밀번호 찾기 — 새 비밀번호 저장. 성공하면 204 이고, 로그인한 기기는 모두 로그아웃돼요.
 * @param body  { resetToken, newPassword }
 */
export const resetPassword = (body) => client.post('/api/auth/password-reset', body)
