import { Accordion, IconButton, ListItem } from '@/components/common'
import { MORE_MENU } from '@/constants/navigation'
import useOverlay from '@/hooks/useOverlay'
import Logo from './Logo'
import styles from './MoreMenu.module.css'

/**
 * 햄버거 버튼으로 여는 더보기 메뉴 (이용안내 / 약관상세 / 고객센터)
 * 메뉴 항목을 누르면 다른 주소로 이동하면서 자연스럽게 닫혀요. (열림 여부는 AppLayout 참고)
 * @param animate  true면 나타날 때 살짝 떠오르는 애니메이션
 */
export default function MoreMenu({ open, onClose, animate = true }) {
  useOverlay(open, onClose)
  if (!open) return null

  return (
    <aside className={`${styles.panel} ${animate ? styles.animated : ''}`} role="dialog" aria-modal="true" aria-label="더보기 메뉴">
      <div className={styles.top}>
        <Logo />
        <IconButton icon="close" label="메뉴 닫기" onClick={onClose} className={styles.close} />
      </div>
      <div className={styles.groups}>
        {MORE_MENU.map((group) => (
          <Accordion key={group.title} title={group.title} icon={group.icon} defaultOpen>
            {group.items.map((item) => (
              <ListItem key={item.to} title={item.label} to={item.to} />
            ))}
          </Accordion>
        ))}
      </div>
    </aside>
  )
}
