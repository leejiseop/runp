package com.runb.api.modules.member.repository;

import com.runb.api.modules.auth.oauth.OAuthProvider;
import com.runb.api.modules.member.entity.MemberSocialAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MemberSocialAccountRepository extends JpaRepository<MemberSocialAccount, Long> {

    // 소셜 로그인: 이 소셜 계정이 연동된 회원을 찾는다. 탈퇴할 때 연동도 함께 지우므로 연동이 있으면 회원도 탈퇴하지 않았다.
    Optional<MemberSocialAccount> findByProviderAndProviderIdAndDeletedAtIsNull(OAuthProvider provider, String providerId);

    // 회원 탈퇴: 연동을 모두 지운다.
    List<MemberSocialAccount> findAllByMemberIdAndDeletedAtIsNull(Long memberId);
}
