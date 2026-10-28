package com.runb.api.modules.member.entity;

import com.runb.api.global.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "member")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class Member extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_id")
    private Long id;

    @Column(name = "login_id", length = 50, nullable = false)
    private String loginId;

    @Column(name = "password", length = 255, nullable = false)
    private String password;

    @Column(name = "email", length = 255, nullable = false)
    private String email;

    @Column(name = "phone", length = 20, nullable = false)
    private String phone;

    // 비밀번호 변경. 해시한 값을 받는다 (평문 저장 금지).
    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    /**
     * 회원 탈퇴: 개인정보(아이디·이메일·휴대폰)를 알아볼 수 없는 값으로 바꾸고 soft delete 한다.
     * 행은 지우지 않는다 — 작성한 코스·후기·모임 기록이 이 회원을 가리키기 때문이다.
     * 바꾼 아이디·이메일은 회원마다 다르고, unique 인덱스는 탈퇴하지 않은 회원만 보므로 같은 아이디·이메일로 다시 가입할 수 있다.
     * @param unusablePassword  아무도 모르는 값의 해시 (예전 비밀번호 해시도 남기지 않는다)
     */
    public void withdraw(String unusablePassword) {
        this.loginId = "withdrawn_" + id;
        this.email = "withdrawn_" + id + "@withdrawn.invalid"; // .invalid 는 실제로 쓸 수 없는 예약 도메인
        this.phone = "";
        this.password = unusablePassword;
        delete();
    }
}
