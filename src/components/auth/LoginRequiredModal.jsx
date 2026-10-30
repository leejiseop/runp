import { useNavigate } from 'react-router-dom'
import { Button, Modal } from '@/components/common'
import { PATHS } from '@/constants/navigation'
import styles from './LoginRequiredModal.module.css'

/**
 * "로그인이 필요해요" 안내 창 (로그인해야 쓸 수 있는 버튼을 비로그인 상태로 눌렀을 때)
 * 문구·버튼은 RequireLogin(로그인이 필요한 화면)과 같게 맞춤
 * @param description  안내 문구 (예: '좋아요를 누르려면 먼저 로그인해 주세요.')
 */
export default function LoginRequiredModal({ open, onClose, description }) {
    const navigate = useNavigate()

    return (
        <Modal
            open={open}
            onClose={onClose}
            title="로그인이 필요해요"
            footer={
                <div className={styles.buttons}>
                    <Button variant="outline" fullWidth onClick={onClose}>
                        닫기
                    </Button>
                    <Button fullWidth onClick={() => navigate(PATHS.LOGIN)}>
                        로그인하러 가기
                    </Button>
                </div>
            }
        >
            <p className={styles.message}>{description}</p>
        </Modal>
    )
}