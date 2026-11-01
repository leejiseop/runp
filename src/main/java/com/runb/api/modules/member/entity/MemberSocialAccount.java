package com.runb.api.modules.member.entity;

import com.runb.api.global.entity.BaseEntity;
import com.runb.api.modules.auth.oauth.OAuthProvider;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 회원과 소셜 계정(구글 등)의 연동. 한 회원이 여러 제공사를 연동할 수 있다.
 * 소셜 로그인 때는 (provider, providerId) 로 회원을 찾는다. 이메일은 제공사 쪽에서 바뀔 수 있어서 키로 쓰지 않는다.
 */
@Entity
@Table(name = "member_social_account")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class MemberSocialAccount extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_social_account_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", length = 20, nullable = false)
    private OAuthProvider provider;

    // 제공사가 주는 사용자 고유 id (구글은 ID 토큰의 sub)
    @Column(name = "provider_id", length = 255, nullable = false)
    private String providerId;

    public static MemberSocialAccount link(Member member, OAuthProvider provider, String providerId) {
        return MemberSocialAccount.builder()
                .member(member)
                .provider(provider)
                .providerId(providerId)
                .build();
    }

    /**
     * 회원 탈퇴: 제공사 사용자 id 도 개인정보라 알아볼 수 없는 값으로 바꾸고 soft delete 한다.
     * unique 인덱스는 탈퇴하지 않은 연동만 보므로, 같은 소셜 계정으로 다시 가입할 수 있다.
     */
    public void withdraw() {
        this.providerId = "withdrawn_" + id;
        delete();
    }
}
