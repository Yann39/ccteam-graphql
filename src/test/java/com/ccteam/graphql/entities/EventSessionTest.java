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

package com.ccteam.graphql.entities;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

class EventSessionTest {

    @Test
    void should_sort_by_position_then_id() {
        final EventSession first = session(9L, 1);
        final EventSession second = session(1L, 2);
        final EventSession secondWithHigherId = session(2L, 2);
        final EventSession withoutPosition = session(3L, null);

        assertThat(new TreeSet<>(List.of(withoutPosition, secondWithHigherId, second, first)))
                .containsExactly(first, second, secondWithHigherId, withoutPosition);
    }

    @Test
    void should_keep_unsaved_sessions_of_different_positions_apart() {
        assertThat(new TreeSet<>(List.of(session(null, 1), session(null, 2)))).hasSize(2);
    }

    @Test
    void equals_is_consistent_with_compare_to() {
        final EventSession session = session(1L, 1);
        final EventSession same = session(1L, 1);

        assertThat(session).isEqualByComparingTo(same).isEqualTo(same).hasSameHashCodeAs(same)
                .isNotEqualTo(session(2L, 1));
    }

    private static EventSession session(Long id, Integer position) {
        final EventSession session = new EventSession();
        session.setId(id);
        session.setPosition(position);
        return session;
    }

}
