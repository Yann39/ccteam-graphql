/*
 * Copyright (c) 2024 by Yann39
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
import com.ccteam.graphql.config.graphql.CustomGraphQLException;
import com.ccteam.graphql.entities.Club;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.model.ClubStats;
import com.ccteam.graphql.repository.ClubRepository;
import com.ccteam.graphql.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Service of the club page: the club itself, its board and its statistics.
 *
 * @author yann39
 * @since 2.0.0
 */
@Service
@Slf4j
public class ClubService {

    /**
     * Maximum length of the description, the size of its column.
     */
    private static final int MAX_DESCRIPTION_LENGTH = 5000;

    /**
     * Earliest founding year accepted.
     */
    private static final int MIN_FOUNDED_YEAR = 1900;

    /**
     * Maximum length of the website address, the size of its column.
     */
    private static final int MAX_WEBSITE_LENGTH = 2048;

    private final ClubRepository clubRepository;
    private final MemberRepository memberRepository;

    public ClubService(ClubRepository clubRepository, MemberRepository memberRepository) {
        this.clubRepository = clubRepository;
        this.memberRepository = memberRepository;
    }

    /**
     * Get the club.
     *
     * @return The club, or a new empty one (not saved) until the club is updated for the first time
     */
    public Club getClub() {
        return clubRepository.findFirstByOrderByIdAsc().orElseGet(Club::new);
    }

    /**
     * Update the description, the founding year and the website of the club, creating its row the first time.
     *
     * @param description The description of the club, blank to remove it
     * @param foundedYear The year the club was founded, or {@code null} to remove it
     * @param website     The address of the website of the club (http or https), blank to remove it
     * @return The updated club
     */
    @Transactional
    public Club updateClub(String description, Integer foundedYear, String website) {
        final String trimmed = description == null || description.isBlank() ? null : description.strip();
        if (trimmed != null && trimmed.length() > MAX_DESCRIPTION_LENGTH) {
            throw new CustomGraphQLException("club_description_too_long",
                    "The description of the club cannot exceed " + MAX_DESCRIPTION_LENGTH + " characters");
        }
        final int currentYear = DateTimeUtils.todayParis().getYear();
        if (foundedYear != null && (foundedYear < MIN_FOUNDED_YEAR || foundedYear > currentYear)) {
            throw new CustomGraphQLException("club_founded_year_invalid",
                    "The founding year must be between " + MIN_FOUNDED_YEAR + " and the current year");
        }
        final String url = website == null || website.isBlank() ? null : website.strip();
        if (url != null && !isWebsite(url)) {
            throw new CustomGraphQLException("club_website_invalid",
                    "The website must be an http or https address of at most " + MAX_WEBSITE_LENGTH + " characters");
        }

        final Club club = clubRepository.findFirstByOrderByIdAsc().orElseGet(Club::new);
        club.setDescription(trimmed);
        club.setFoundedYear(foundedYear);
        club.setWebsite(url);
        if (club.getId() != null) {
            club.setModifiedOn(DateTimeUtils.nowUtc());
        }
        return clubRepository.save(club);
    }

    /**
     * Tell whether the given address can be the website of the club: an absolute http or https address, with a host,
     * that fits its column.
     *
     * @param url The address, already stripped
     * @return {@code true} if the address is valid
     */
    private static boolean isWebsite(String url) {
        if (url.length() > MAX_WEBSITE_LENGTH) {
            return false;
        }
        try {
            final URI uri = new URI(url);
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /**
     * Get the members of the board.
     *
     * @return The members holding a board role, in the order of the roles (president first)
     */
    public List<Member> getBoard() {
        return memberRepository.findByBoardRoleIsNotNull().stream()
                .sorted(Comparator.comparing(Member::getBoardRole))
                .toList();
    }

    /**
     * Compute the statistics of the club.
     *
     * @return The statistics of the club, see {@link ClubStats}
     */
    @Transactional(readOnly = true)
    public ClubStats getStats() {
        final LocalDateTime now = DateTimeUtils.nowParis();
        return new ClubStats(
                clubRepository.countMembersPerYear(now.getYear()),
                clubRepository.countPastEventsPerYear(now),
                clubRepository.countPastRidesPerYear(now),
                clubRepository.countPastEventsPerCircuit(now)
        );
    }
}
