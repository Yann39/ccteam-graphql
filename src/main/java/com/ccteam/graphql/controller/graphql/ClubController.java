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

package com.ccteam.graphql.controller.graphql;

import com.ccteam.graphql.entities.Club;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.model.ClubStats;
import com.ccteam.graphql.service.ClubService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

import java.util.List;

/**
 * Club GraphQL controller, for the club page of the application.
 * <p>
 * The board and the statistics are fields of the club, only computed when the client asks for them.
 *
 * @author yann39
 * @since 2.0.0
 */
@Controller
@Slf4j
public class ClubController {

    private final ClubService clubService;

    public ClubController(ClubService clubService) {
        this.clubService = clubService;
    }

    /**
     * Get the club.
     *
     * @return The club, empty until an administrator describes it
     */
    @PreAuthorize("hasRole('GUEST')")
    @QueryMapping
    public Club getClub() {
        log.info("Received call to getClub");
        return clubService.getClub();
    }

    /**
     * Update the description, the founding year and the website of the club.
     *
     * @param description The description of the club, blank to remove it
     * @param foundedYear The year the club was founded, or {@code null} to remove it
     * @param website     The address of the website of the club (http or https), blank to remove it
     * @return The updated club
     */
    @PreAuthorize("hasRole('ADMIN')")
    @MutationMapping
    public Club updateClub(@Argument String description, @Argument Integer foundedYear, @Argument String website) {
        log.info("Received call to updateClub with parameters foundedYear = {}, website = {}", foundedYear, website);
        return clubService.updateClub(description, foundedYear, website);
    }

    /**
     * Get the members of the board of the club.
     *
     * @param club The club
     * @return The members holding a board role, president first
     */
    @PreAuthorize("hasRole('GUEST')")
    @SchemaMapping(typeName = "Club", field = "board")
    public List<Member> board(Club club) {
        return clubService.getBoard();
    }

    /**
     * Get the statistics of the club.
     *
     * @param club The club
     * @return The statistics of the club
     */
    @PreAuthorize("hasRole('GUEST')")
    @SchemaMapping(typeName = "Club", field = "stats")
    public ClubStats stats(Club club) {
        return clubService.getStats();
    }
}
