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

package com.ccteam.graphql.config.demo;

import com.ccteam.graphql.controller.rest.DemoController;
import jakarta.annotation.Nonnull;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * On the demo instance, refuse the REST endpoints and the web pages that would write to the database or send e-mails
 * (registration, authentication, device verification, avatar upload, account deletion...).
 * <p>
 * Only {@code POST /rest/demoLogin} is left open, it is the only way to get a token on the demo instance.
 *
 * @author yann39
 * @since 1.4.0
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "ct.demo", name = "enabled", havingValue = "true")
public class DemoRestGuardFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(@Nonnull HttpServletRequest request,
                                    @Nonnull HttpServletResponse response,
                                    @Nonnull FilterChain chain) throws ServletException, IOException {
        final String path = request.getRequestURI().substring(request.getContextPath().length());
        final boolean refused = (path.startsWith("/rest/") && !path.equals(DemoController.DEMO_LOGIN_PATH))
                || path.startsWith("/requestDeleteAccount");
        if (refused) {
            log.info("Request to {} refused on the demo instance", path);
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        chain.doFilter(request, response);
    }

}
