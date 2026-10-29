import client from './client'

/**
 * 약관 상세 (항상 최신 개정본, 로그인 없이 조회) — runp-api TermsController
 * @param type  서버 TermsType (SERVICE | PRIVACY_COLLECTION | LOCATION | PRIVACY_POLICY)
 * @returns { termsRevisionId, type, title, version, content, mandatory }
 *          아직 등록되지 않은 약관이면 404
 */
export const getTerms = (type) => client.get(`/api/terms/${type}`)

/**
 * 내 약관 동의 내역 (로그인 필요, 개인정보 처리방침은 빠져요) — runp-api MemberTermsController
 * @returns { consents: [{ type, title, termsRevisionId, version, mandatory, agreed, agreedVersion, agreedAt, revokedAt }] }
 *          agreed: 최신 개정본에 지금 동의 중인지. 이전 버전에만 동의했으면 false 이고 agreedVersion 에 그 버전이 와요
 */
export const getMyConsents = () => client.get('/api/members/me/terms')

/**
 * 약관 동의 (최신 개정본만)
 * 400: 중복·최신 개정본 아님 / 404: 없는 개정본 / 409: 이미 동의 중
 * @param termsRevisionIds  동의할 개정본 id 목록 (getMyConsents 의 termsRevisionId)
 * @returns { consents: [{ termsRevisionId, type, version, agreedAt }] }
 */
export const agreeTerms = (termsRevisionIds) => client.post('/api/users/me/consents', { termsRevisionIds })

/**
 * 약관 동의 취소 (선택 약관만, 성공하면 204)
 * 403: 필수 약관 / 404: 지금 동의 중이 아님
 */
export const revokeConsent = (termsRevisionId) => client.delete(`/api/users/me/consents/${termsRevisionId}`)
