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

package com.ccteam.graphql.config.security;

import com.ccteam.graphql.config.graphql.CustomGraphQLException;
import com.ccteam.graphql.entities.Member;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;

/**
 * Authorization guard for the data that only its owner, or an admin, can modify.
 *
 * @author yann39
 * @since 1.4.0
 */
@Slf4j
public final class OwnershipGuard {

    private OwnershipGuard() {
    }

    /**
     * Check that the caller is the specified owner, or an admin.
     *
     * @param owner          The owner of the data, {@code null} if it has none (only admins are allowed then)
     * @param authentication The current Spring Security authentication
     * @throws CustomGraphQLException with the {@code forbidden} code if the caller is not allowed
     */
    public static void checkOwnerOrAdmin(Member owner, Authentication authentication) {
        if (isAdmin(authentication)) {
            return;
        }
        if (owner == null || owner.getEmail() == null || !owner.getEmail().equalsIgnoreCase(authentication.getName())) {
            log.warn("Caller {} tried to modify data of member {}, refused", authentication.getName(),
                    owner == null ? null : owner.getId());
            throw new CustomGraphQLException("forbidden", "You can only modify your own data");
        }
    }

    /**
     * Whether the caller is an admin.
     *
     * @param authentication The current Spring Security authentication
     * @return {@code true} if the caller is an admin, {@code false} otherwise
     */
    public static boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

}
