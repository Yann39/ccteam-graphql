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

package com.ccteam.graphql;

import com.ccteam.graphql.config.graphql.CustomGraphQLException;
import com.ccteam.graphql.entities.Bike;
import com.ccteam.graphql.entities.Member;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * Entities and assertions shared by the unit tests.
 */
public final class TestFixtures {

    private TestFixtures() {
    }

    public static Member member(long id, String email) {
        final Member member = new Member();
        member.setId(id);
        member.setFirstName("Jane");
        member.setLastName("Doe");
        member.setEmail(email);
        member.setRole(Member.Role.ROLE_MEMBER);
        return member;
    }

    public static Bike bike(long id, Member owner) {
        final Bike bike = new Bike();
        bike.setId(id);
        bike.setManufacturer("Yamaha");
        bike.setModelName("R6");
        bike.setMember(owner);
        return bike;
    }

    public static Authentication authentication(String email, Member.Role role) {
        return UsernamePasswordAuthenticationToken.authenticated(email, null, List.of(role));
    }

    /**
     * Assert that the call fails with a {@link CustomGraphQLException} carrying the given error code, which is what
     * the mobile application relies on.
     */
    public static void assertErrorCode(String expectedCode, ThrowingCallable call) {
        final CustomGraphQLException exception = catchThrowableOfType(CustomGraphQLException.class, call);
        assertThat(exception).as("exception with code %s", expectedCode).isNotNull();
        assertThat(exception.getExtensions()).containsEntry("errorCode", expectedCode);
    }

}
