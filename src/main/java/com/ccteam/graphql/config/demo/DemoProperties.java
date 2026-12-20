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

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Custom properties of the public demo instance.
 * <p>
 * The demo runs the same application a second time, on its own database filled with fictitious data. When
 * {@link #enabled} is set, the instance:
 * <ul>
 *   <li>exposes {@code POST /rest/demoLogin}, which returns a token for the {@link #email} account without passcode,
 *   OTP or device verification</li>
 *   <li>refuses every GraphQL mutation, whoever the caller is</li>
 *   <li>refuses the other REST endpoints (registration, authentication, avatar upload...) and the account deletion
 *   page</li>
 *   <li>never sends push notifications, even if a Firebase service account is configured</li>
 * </ul>
 *
 * @author yann39
 * @since 1.4.0
 */
@ConfigurationProperties(prefix = "ct.demo")
@Getter
@Setter
public class DemoProperties {

    /**
     * Whether this instance is the public demo instance. Must stay {@code false} on the production instance.
     */
    private boolean enabled = false;

    /**
     * E-mail address of the demo account, the member must have the {@code ROLE_DEMO} role
     */
    private String email = "demo@example.com";

}
