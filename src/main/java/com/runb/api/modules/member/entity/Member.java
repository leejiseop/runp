package com.runb.api.modules.member.entity;

import com.runb.api.global.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.UUID;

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

    // 소셜 로그인으로 가입한 회원은 null (비밀번호 찾기로 정하면 아이디 로그인도 할 수 있다)
    @Column(name = "password", length = 255)
    private String password;

    @Column(name = "email", length = 255, nullable = false)
    private String email;

    // 소셜 로그인으로 가입한 회원은 null
    @Column(name = "phone", length = 20)
    private String phone;

    /**
     * 소셜 로그인으로 가입: 비밀번호·휴대폰 번호 없이 만든다.
     * 아이디는 "{제공사}_{난수 12자}" 로 자동으로 만든다 (예: google_3f9a0c1b7e2d).
     * 일반 가입 아이디는 영문 소문자·숫자만 쓰므로 "_" 가 들어간 이 아이디와 겹치지 않는다.
     * @param email 소문자로 바꾼 이메일
     */
    public static Member socialSignup(String loginIdPrefix, String email) {
        return Member.builder()
                .loginId(loginIdPrefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12))
                .email(email)
                .build();
    }

    public boolean hasPassword() {
        return password != null;
    }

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
