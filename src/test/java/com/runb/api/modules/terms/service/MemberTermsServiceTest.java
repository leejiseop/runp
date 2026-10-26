package com.runb.api.modules.terms.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.terms.entity.MemberTerms;
import com.runb.api.modules.terms.entity.Terms;
import com.runb.api.modules.terms.entity.TermsRevision;
import com.runb.api.modules.terms.entity.TermsType;
import com.runb.api.modules.terms.repository.MemberTermsRepository;
import com.runb.api.modules.terms.repository.TermsRevisionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberTermsServiceTest {

    @Mock
    private TermsRevisionRepository termsRevisionRepository;

    @Mock
    private MemberTermsRepository memberTermsRepository;

    @InjectMocks
    private MemberTermsService memberTermsService;

    @Captor
    private ArgumentCaptor<List<MemberTerms>> savedCaptor;

    private final Member member = Member.builder().id(1L).loginId("runner01").build();

    private static TermsRevision revision(long id, TermsType type, boolean mandatory) {
        Terms terms = Terms.builder().id(id).type(type).title(type.name()).build();
        return TermsRevision.builder().id(id).terms(terms).version("1.0").isMandatory(mandatory).build();
    }

    @BeforeEach
    void setUp() {
        // 필수: 서비스이용약관, 개인정보 수집 / 선택: 위치정보
        when(termsRevisionRepository.findLatestRevisions()).thenReturn(List.of(
                revision(1L, TermsType.SERVICE, true),
                revision(2L, TermsType.PRIVACY_COLLECTION, true),
                revision(3L, TermsType.LOCATION, false)
        ));
    }

    @Test
    void 동의한_약관만_최신_개정본으로_저장한다() {
        memberTermsService.agreeOnSignup(member, EnumSet.of(TermsType.SERVICE, TermsType.PRIVACY_COLLECTION));

        verify(memberTermsRepository).saveAll(savedCaptor.capture());
        List<MemberTerms> saved = savedCaptor.getValue();
        assertThat(saved).extracting(agreement -> agreement.getTermsRevision().getId()).containsExactly(1L, 2L);
        assertThat(saved).allSatisfy(agreement -> {
            assertThat(agreement.getMember()).isSameAs(member);
            assertThat(agreement.getAgreedAt()).isNotNull();
            assertThat(agreement.getRevokedAt()).isNull();
        });
    }

    @Test
    void 선택_약관에_동의하면_함께_저장한다() {
        memberTermsService.agreeOnSignup(
                member,
                EnumSet.of(TermsType.SERVICE, TermsType.PRIVACY_COLLECTION, TermsType.LOCATION)
        );

        verify(memberTermsRepository).saveAll(savedCaptor.capture());
        assertThat(savedCaptor.getValue()).hasSize(3);
    }

    @Test
    void 필수_약관에_동의하지_않으면_400() {
        assertThatThrownBy(() -> memberTermsService.agreeOnSignup(member, EnumSet.of(TermsType.SERVICE)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("PRIVACY_COLLECTION");
        verify(memberTermsRepository, never()).saveAll(anyList());
    }

    @Test
    void 등록되지_않은_약관에_동의했다고_보내면_400() {
        EnumSet<TermsType> agreed = EnumSet.of(TermsType.SERVICE, TermsType.PRIVACY_COLLECTION, TermsType.PRIVACY_POLICY);

        assertThatThrownBy(() -> memberTermsService.agreeOnSignup(member, agreed))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("PRIVACY_POLICY");
        verify(memberTermsRepository, never()).saveAll(any());
    }
}
