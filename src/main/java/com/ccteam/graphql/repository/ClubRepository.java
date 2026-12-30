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

package com.ccteam.graphql.repository;

import com.ccteam.graphql.entities.Club;
import com.ccteam.graphql.model.CircuitCount;
import com.ccteam.graphql.model.YearCount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository of the {@link Club}, along with the queries of the club statistics.
 *
 * @author yann39
 * @since 2.0.0
 */
@Repository
public interface ClubRepository extends JpaRepository<Club, Long> {

    /**
     * Get the club, the table holds a single row (the first one is taken should there be several).
     *
     * @return The optional club, empty until the club is updated for the first time
     */
    Optional<Club> findFirstByOrderByIdAsc();

    /**
     * Count the members per year, a member counting for a year when they have a membership fee for it.
     *
     * @param lastYear The last year to count, the following ones are left out
     * @return The number of members per year, sorted by year
     */
    @Query("select new com.ccteam.graphql.model.YearCount(f.year, count(f)) " +
           "from MembershipFee f " +
           "where f.year <= :lastYear " +
           "group by f.year " +
           "order by f.year")
    List<YearCount> countMembersPerYear(int lastYear);

    /**
     * Count the events already over, per year of their start.
     *
     * @param now The current time of the club
     * @return The number of events per year, sorted by year
     */
    @Query("select new com.ccteam.graphql.model.YearCount(year(e.startDate), count(e)) " +
           "from Event e " +
           "where e.endDate < :now " +
           "group by year(e.startDate) " +
           "order by year(e.startDate)")
    List<YearCount> countPastEventsPerYear(LocalDateTime now);

    /**
     * Count the participations to the events already over, per year of their start.
     *
     * @param now The current time of the club
     * @return The number of participations per year, sorted by year
     */
    @Query("select new com.ccteam.graphql.model.YearCount(year(e.startDate), count(p)) " +
           "from Event e " +
           "join e.participants p " +
           "where e.endDate < :now " +
           "group by year(e.startDate) " +
           "order by year(e.startDate)")
    List<YearCount> countPastRidesPerYear(LocalDateTime now);

    /**
     * Count the events already over per circuit, whatever the version of the circuit they were held on.
     *
     * @param now The current time of the club
     * @return The number of events per circuit, the most visited first, then by name
     */
    @Query("select new com.ccteam.graphql.model.CircuitCount(c.name, count(e)) " +
           "from Event e " +
           "join e.track t " +
           "join t.circuit c " +
           "where e.endDate < :now " +
           "group by c.id, c.name " +
           "order by count(e) desc, c.name")
    List<CircuitCount> countPastEventsPerCircuit(LocalDateTime now);
}
