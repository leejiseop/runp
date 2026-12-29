import {Card} from '@/components/common'
import styles from './CourseMatchCard.module.css'

/**
 * ======== 기존 코스와 경로 비교 카드 ========
 * 기존 코스와 같은 길인지 보여주고 저장 방법(같은 코스 / 새 코스)을 고르게 함
 *
 * [쓰는 곳] CourseGpsResultPage.jsx (러닝 기록 화면) 오른쪽 카드
 * [받는 값] 부모(러닝 기록 화면)가 유사 코스 조회 API 응답을 받아서 props로 넘겨줌
 *      러닝 기록 화면 useEffect -> findSimilarCourse -> 서버 POST /api/gps/courses/similar
 *      -> 응답을 matchedCourse, matchStatus에 저장 -> 이 카드로 전달
 *
 * @param matchedCourse 서버가 찾은 같은 코스 {courseId, courseName, locationName, distanceM } (없으면 null)
 * @param status    'loading' | 'done' | 'error'
 * @param choice    지금 고른 저장 방법 'same'(같은 코스로 완주 기록) | 'new'(새 코스로 공개)
 * @param onChoiceChange 버튼을 누르면 부르는 함수 = 부모의 setChoice -> 부모의 handleSave가 이 값으로 저장 방법을 정함
 */
export default function CourseMatchCard({matchedCourse, status, choice, onChoiceChange}) {
    return (
        <Card className={styles.card}>
            <h3 className={styles.title}>기존 코스와 경로 비교</h3>
            {/* 비교 결과 문구: 부모가 넘겨준 status에 따라 하나만 보여줌 */}
            <p className={styles.result}>
                {/* 서버에 물어보는 중 (부모의 matchStatus 처음 값) */}
                {status === 'loading' && '기존 코스와 경로를 비교하는 중이에요...'}

                {/* 서버 오류/연결 실패 (부모 useEffect의 .catch에서 'error'로 바뀜) */}
                {status === 'error' && '기존 코스와 비교하지 못했어요. 새 코스로 공개할 수 있어요.'}

                {/* 서버 응답을 받음 (부모 useEffect의 .then에서 'done'으로 바뀜) */}
                {status === 'done' &&
                    (matchedCourse ? (
                        // 같은 코스가 있음 -> 서버 응답의 이름/자치구/거리로 문구 만들기
                        <>
                            <strong>{matchedCourse.courseName}</strong>
                            ({matchedCourse.locationName} · {(matchedCourse.distanceM / 1000).toFixed(1)}km)와(과) 같은
                            코스예요.
                        </>
                    ) : (
                        // 같은 코스가 없음 (서버가 similarCourse: null을 보냄, 에러 아님)
                        '일치하는 기존 코스가 없어요.'
                    ))}
            </p>

            <div className={styles.options}>
                {/* "같은 코스로 완주 기록" 버튼: 서버가 같은 코스를 찾았을 때만 보임 */}
                {matchedCourse && (
                    <button
                        type="button"
                        className={`${styles.option} ${choice === 'same' ? styles.selected : ''}`} // 고른 버튼만 파랗게
                        aria-pressed={choice === 'same'}    // 화면 낭독기용: 눌린 상태인지 알려줌
                        onClick={() => onChoiceChange('same')}  // 부모 choice를 'same'으로 -> 저장하면 완주 기록
                    >같은 코스로
                        <br/>
                        완주 기록
                    </button>
                )}

                {/* "새 코스로 공개" 버튼: 항상 보임 */}
                <button
                    type="button"
                    className={`${styles.option} ${choice === 'new' ? styles.selected : ''}`}
                    aria-pressed={choice === 'new'}
                    onClick={() => onChoiceChange('new')} // 부모 choice를 'new'로 → 저장하면 코스 확인 화면으로
                >
                    새 코스로
                    <br/>
                    공개
                </button>
            </div>
        </Card>
    )
}
