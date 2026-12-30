/*
 * Copyright (c) 2026 by Yann39
 *
 * This file is part of CCTeam GraphQL application.
 *
 * CCTeam GraphQL is free software: you can redistribute it
 * and/or modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * CCTeam GraphQL is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with CCTeam GraphQL. If not, see <http://www.gnu.org/licenses/>.
 *
 */

package com.ccteam.graphql.service;

import com.ccteam.graphql.config.DateTimeUtils;
import com.ccteam.graphql.entities.Club;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.enums.BoardRole;
import com.ccteam.graphql.repository.ClubRepository;
import com.ccteam.graphql.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.assertErrorCode;
import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClubServiceTest {

    @Mock
    private ClubRepository clubRepository;
    @Mock
    private MemberRepository memberRepository;
    @InjectMocks
    private ClubService service;

    @BeforeEach
    void setUp() {
        lenient().when(clubRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void should_return_an_empty_club_before_the_first_update() {
        assertThat(service.getClub().getId()).isNull();
    }

    @Test
    void should_create_the_club_on_the_first_update() {
        final Club club = service.updateClub(" # Our club ", 2005, " https://example.com/club ");

        assertThat(club.getDescription()).isEqualTo("# Our club");
        assertThat(club.getFoundedYear()).isEqualTo(2005);
        assertThat(club.getWebsite()).isEqualTo("https://example.com/club");
        assertThat(club.getModifiedOn()).isNull();
    }

    @Test
    void should_update_the_existing_club_and_clear_blank_values() {
        final Club existing = new Club();
        existing.setId(1L);
        existing.setDescription("Old");
        existing.setWebsite("https://old.example.com");
        when(clubRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));

        assertThat(service.updateClub(" ", null, "")).isSameAs(existing);
        assertThat(existing.getDescription()).isNull();
        assertThat(existing.getWebsite()).isNull();
        assertThat(existing.getModifiedOn()).isNotNull();
    }

    @Test
    void should_limit_the_description_length() {
        final String longest = "a".repeat(5000);

        assertThat(service.updateClub(longest, null, null).getDescription()).hasSize(5000);
        assertErrorCode("club_description_too_long", () -> service.updateClub(longest + "a", null, null));
    }

    @Test
    void should_limit_the_founded_year() {
        final int currentYear = DateTimeUtils.todayParis().getYear();

        assertThat(service.updateClub(null, 1900, null).getFoundedYear()).isEqualTo(1900);
        assertThat(service.updateClub(null, currentYear, null).getFoundedYear()).isEqualTo(currentYear);
        assertErrorCode("club_founded_year_invalid", () -> service.updateClub(null, 1899, null));
        // two years ahead, so the test holds on New Year's Eve
        assertErrorCode("club_founded_year_invalid", () -> service.updateClub(null, currentYear + 2, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"example.com", "ftp://example.com", "javascript:alert(1)", "https://", "https:///path",
            "https://exa mple.com"})
    void should_refuse_an_invalid_website(String website) {
        assertErrorCode("club_website_invalid", () -> service.updateClub(null, null, website));
        verify(clubRepository, never()).save(any());
    }

    @Test
    void should_refuse_a_too_long_website() {
        final String website = "https://example.com/" + "a".repeat(2048);

        assertErrorCode("club_website_invalid", () -> service.updateClub(null, null, website));
    }

    @Test
    void should_sort_the_board_by_role() {
        final Member first = member(1L, "a@example.com");
        first.setBoardRole(BoardRole.values()[0]);
        final Member second = member(2L, "b@example.com");
        second.setBoardRole(BoardRole.values()[1]);
        when(memberRepository.findByBoardRoleIsNotNull()).thenReturn(List.of(second, first));

        assertThat(service.getBoard()).containsExactly(first, second);
    }

}
