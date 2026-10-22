import { Card } from '@/components/common'
import styles from './CourseMatchCard.module.css'

/**
 * 기존 코스와의 경로 일치 여부 + 저장 방법 선택
 * @param matchedCourse  비슷한 기존 코스 (없으면 undefined → '새 코스로 공개'만 가능)
 * @param choice         'same'(같은 코스로 완주 기록) | 'new'(새 코스로 공개)
 * TODO: 코스 유사도 판단은 서버에서. 기능이 빠지면 이 컴포넌트와 utils/courseMatch.js를 지우면 돼요.
 */
export default function CourseMatchCard({ matchedCourse, choice, onChoiceChange }) {
  return (
    <Card className={styles.card}>
      <h3 className={styles.title}>기존 코스와 경로 비교</h3>
      <p className={styles.result}>
        {matchedCourse ? (
          <>
            <strong>{matchedCourse.title}</strong>와(과) 경로가 비슷해요.
          </>
        ) : (
          '일치하는 기존 코스가 없어요.'
        )}
      </p>
      <div className={styles.options}>
        {matchedCourse && (
          <button
            type="button"
            className={`${styles.option} ${choice === 'same' ? styles.selected : ''}`}
            aria-pressed={choice === 'same'}
            onClick={() => onChoiceChange('same')}
          >
            같은 코스로
            <br />
            완주 기록
          </button>
        )}
        <button
          type="button"
          className={`${styles.option} ${choice === 'new' ? styles.selected : ''}`}
          aria-pressed={choice === 'new'}
          onClick={() => onChoiceChange('new')}
        >
          새 코스로
          <br />
          공개
        </button>
      </div>
    </Card>
  )
}
