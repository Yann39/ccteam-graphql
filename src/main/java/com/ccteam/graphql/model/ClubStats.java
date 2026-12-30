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

package com.ccteam.graphql.model;

import java.util.List;

/**
 * Statistics of the club, computed on the fly for the club page of the application.
 * <p>
 * The yearly counts are sorted by year and skip the years without data. The events and the participations only count
 * the events already over, a planned event is not ridden yet.
 *
 * @param membersPerYear Number of members per year, a member counting for a year when they have a membership fee
 *                       for it, up to the current year
 * @param eventsPerYear  Number of events already over, per year of their start
 * @param ridesPerYear   Number of participations to the events already over, per year of their start
 * @param circuits       Number of events already over per circuit, the most visited first
 * @author yann39
 * @since 2.0.0
 */
public record ClubStats(
        List<YearCount> membersPerYear,
        List<YearCount> eventsPerYear,
        List<YearCount> ridesPerYear,
        List<CircuitCount> circuits
) {
}
