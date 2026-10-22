import { Link } from 'react-router-dom'
import { Badge, PageTitle } from '@/components/common'
import Icon from '@/components/icons/Icon'
import { PATHS } from '@/constants/navigation'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import styles from './CourseCreatePage.module.css'

const METHOD_OPTIONS = [
  {
    to: null, // TODO: GPS로 경로 기록하는 화면 (준비 중)
    icon: 'route',
    title: 'GPS 기반 코스 생성',
    description: '직접 달리면서 이동한 경로를 그대로 코스로 만들어요. 실제로 달린 길이라 정확해요.',
  },
  {
    to: PATHS.COURSE_DRAW,
    icon: 'edit',
    title: '코스 직접 그리기',
    description: '지도에서 지점을 하나씩 찍어 경로를 그려요. 달리기 전에 미리 코스를 계획할 때 좋아요.',
  },
]

/** 코스 생성 탭: 만드는 방법 선택 */
export default function CourseCreatePage() {
  const resetDraft = useCourseDraftStore((state) => state.reset)

  return (
    <>
      <PageTitle title="코스 만들기" description="어떤 방법으로 코스를 만들까요?" />
      <ul className={styles.options}>
        {METHOD_OPTIONS.map((option) => (
          <li key={option.title}>
            {option.to ? (
              // 새로 만들기 시작: 이전에 그리던 경로 비우기
              <Link to={option.to} onClick={resetDraft} className={styles.option}>
                <OptionContent option={option} />
                <Icon name="chevronRight" size={20} className={styles.chevron} />
              </Link>
            ) : (
              // 아직 화면이 없는 방법: 누를 수 없게
              <div className={`${styles.option} ${styles.disabled}`} aria-disabled="true">
                <OptionContent option={option} />
                <Badge tone="gray" variant="soft">
                  준비 중
                </Badge>
              </div>
            )}
          </li>
        ))}
      </ul>
    </>
  )
}

function OptionContent({ option }) {
  return (
    <>
      <span className={styles.icon}>
        <Icon name={option.icon} size={28} />
      </span>
      <span className={styles.text}>
        <strong className={styles.title}>{option.title}</strong>
        <span className={styles.description}>{option.description}</span>
      </span>
    </>
  )
}
