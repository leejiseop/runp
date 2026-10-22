import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import { CURRENT_USER } from '@/constants/user'
import { MEETINGS } from '@/mocks/meetings'
import { findMyActiveMeeting, getNowLabel } from '@/utils/meeting'

/**
 * 모임 데이터 저장소 (API 연동 전 임시)
 * 화면에서는 이렇게 꺼내 써요:
 *   const meetings = useMeetingStore((state) => state.meetings)
 *   const joinMeeting = useMeetingStore((state) => state.joinMeeting)
 */
const useMeetingStore = create(
  persist(
    (set, get) => {
      // id가 같은 모임 하나만 changes(meeting)의 결과로 덮어쓰기
      const updateMeeting = (id, changes) =>
        set((state) => ({
          meetings: state.meetings.map((meeting) => (meeting.id === id ? { ...meeting, ...changes(meeting) } : meeting)),
        }))

      return {
        meetings: MEETINGS,

        // TODO: POST /api/meetings
        createMeeting: ({ courseId, date, time, paceSec, max }) => {
          const newMeeting = {
            id: Date.now(),
            courseId, date, time, paceSec, max,
            status: 'OPEN',
            host: CURRENT_USER.name,
            participants: [CURRENT_USER.name], // 방장은 자동 참가
            comments: [],
          }
          set((state) => ({ meetings: [newMeeting, ...state.meetings] }))
          return newMeeting.id
        },

        joinMeeting: (id) => {
          // 모임은 한 번에 하나만: 이미 참가 중이면 아무것도 하지 않아요 (화면에서 안내 메시지를 먼저 띄워요)
          if (findMyActiveMeeting(get().meetings, CURRENT_USER.name)) return
          updateMeeting(id, (meeting) => ({ participants: [...meeting.participants, CURRENT_USER.name] }))
        },

        leaveMeeting: (id) =>
          updateMeeting(id, (meeting) => ({ participants: meeting.participants.filter((name) => name !== CURRENT_USER.name) })),

        addComment: (id, content) =>
          updateMeeting(id, (meeting) => ({
            comments: [...meeting.comments, { id: Date.now(), author: CURRENT_USER.name, content, createdAt: getNowLabel() }],
          })),

        startMeeting: (id) => updateMeeting(id, () => ({ status: 'RUNNING' })),

        finishMeeting: (id) => updateMeeting(id, () => ({ status: 'FINISHED' })),
      }
    },
    // 새로고침해도 개설한 모임이 남아 있도록 sessionStorage에 저장 (API 연동 후 제거)
    // 임시 데이터 구조를 바꾸면 이름 끝 숫자를 올려서 예전 저장값을 무시하게 해요.
    { name: 'runp-meetings-v2', storage: createJSONStorage(() => sessionStorage) },
  ),
)

export default useMeetingStore
